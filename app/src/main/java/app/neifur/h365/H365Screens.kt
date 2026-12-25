package app.neifur.h365

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.neifur.AnimeStub
import app.neifur.container
import app.neifur.data.a365.Series
import app.neifur.ui.LocalAppearance
import app.neifur.ui.NavBarStyle
import app.neifur.ui.Nf
import app.neifur.ui.NfDialog
import app.neifur.ui.NfMotion
import app.neifur.ui.Type
import app.neifur.ui.bottomBarContentPadding
import app.neifur.ui.pressable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class H365Toast(val text: String, val onUndo: (() -> Unit)? = null)

/** Only this H365 entry may be closed, including during a synchronous lifecycle callback from pop. */
internal fun h365ExitHandler(isCurrent: () -> Boolean, pop: () -> Unit): () -> Unit {
    var closing = false
    return {
        if (!closing && isCurrent()) {
            closing = true
            pop()
        }
    }
}

@Composable
fun H365RootScreen(hostLifecycle: Lifecycle, onExit: () -> Unit) {
    val ctx = LocalContext.current
    val vault = remember(ctx) { ctx.container.h365 }
    val scope = rememberCoroutineScope()

    val flagSecure by vault.flagSecure.collectAsStateWithLifecycle()
    val blurPosters by vault.blurPosters.collectAsStateWithLifecycle()
    val account by vault.account.collectAsStateWithLifecycle()
    val navStyle = LocalAppearance.current.navBar

    var tab by rememberSaveable { mutableStateOf(H365Tab.Home) }
    var detailStack by remember { mutableStateOf<List<Pair<Long, AnimeStub>>>(emptyList()) }
    var pendingCatalogGenreId by remember { mutableStateOf<Int?>(null) }
    var pendingCatalogFocusSearch by remember { mutableStateOf(false) }

    var showSignIn by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showWipeConfirm by remember { mutableStateOf(false) }
    var quickTarget by remember { mutableStateOf<Triple<AnimeStub, Series?, Boolean>?>(null) }
    var toast by remember { mutableStateOf<H365Toast?>(null) }

    LaunchedEffect(toast) {
        val cur = toast ?: return@LaunchedEffect
        delay(if (cur.onUndo != null) 4500L else 2800L)
        if (toast === cur) toast = null
    }

    LaunchedEffect(Unit) { vault.refreshAccount() }

    DisposableEffect(flagSecure, ctx) {
        val window = (ctx as? Activity)?.window
        if (window != null) {
            if (flagSecure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }

    DisposableEffect(hostLifecycle, vault, onExit) {
        val obs = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    vault.launchingPlayer = false
                    if (vault.autoLockedFromPlayer) {
                        vault.autoLockedFromPlayer = false
                        vault.clearImageMemoryCache()
                        onExit()
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    if (vault.autoLockOnBackground.value && !vault.launchingPlayer) {
                        vault.clearImageMemoryCache()
                        onExit()
                    }
                }
                else -> {}
            }
        }
        hostLifecycle.addObserver(obs)
        onDispose {
            hostLifecycle.removeObserver(obs)
            vault.clearImageMemoryCache()
        }
    }

    BackHandler {
        if (detailStack.isNotEmpty()) detailStack = detailStack.dropLast(1)
        else onExit()
    }

    val openSeries: (Series) -> Unit = { s ->
        detailStack = detailStack + (s.id to s.h365Stub())
    }
    val openEntry: (Long, AnimeStub) -> Unit = { id, stub ->
        detailStack = detailStack + (id to stub)
    }
    val showNotice: (String, (() -> Unit)?) -> Unit = { msg, undo ->
        toast = H365Toast(msg, undo)
    }
    val forgetHistoryWithUndo: (String) -> Unit = { animeId ->
        scope.launch {
            val savedPick = vault.prefs.pick(animeId)
            val removed = vault.history.value.filter { it.animeId == animeId }
            vault.prefs.removeFromHistory(animeId)
            if (removed.isNotEmpty()) {
                showNotice("Убрано из «Продолжить»") {
                    toast = null
                    scope.launch { vault.prefs.restoreHistoryEntries(removed, savedPick) }
                }
            }
        }
    }

    H365Theme(blurPosters = blurPosters) {
        Box(Modifier.fillMaxSize().background(Nf.Ink)) {
            val readError by vault.prefs.reads.failed.collectAsStateWithLifecycle()
            if (readError) {
                app.neifur.ui.EmptyState(
                    "Не удалось прочитать настройки H365",
                    modifier = Modifier.align(androidx.compose.ui.Alignment.Center),
                    action = "Повторить",
                    onAction = vault.prefs.reads::retry,
                )
                return@Box
            }
            val activeDetail = detailStack.lastOrNull()
            if (activeDetail != null) {
                H365DetailScreen(
                    seriesId = activeDetail.first,
                    stub = activeDetail.second,
                    vault = vault,
                    onSignIn = { showSignIn = true },
                    onOpenSeries = openSeries,
                    onOpenGenre = { gid ->
                        pendingCatalogGenreId = gid
                        detailStack = emptyList()
                        tab = H365Tab.Catalog
                    },
                    onLongPress = { s -> quickTarget = Triple(s.h365Stub(), s, false) },
                    onNotice = { showNotice(it, null) },
                    onBack = { detailStack = detailStack.dropLast(1) },
                )
            } else {
                val content: @Composable (Modifier) -> Unit = { mod ->
                    Box(mod) {
                        AnimatedContent(
                            targetState = tab,
                            transitionSpec = {
                                val dir = if (targetState.ordinal > initialState.ordinal) 1 else -1
                                (slideInHorizontally(tween(240, easing = NfMotion.EaseStandard)) { dir * it / 8 } + fadeIn(tween(200))) togetherWith
                                    (slideOutHorizontally(tween(240, easing = NfMotion.EaseStandard)) { -dir * it / 8 } + fadeOut(tween(140)))
                            },
                            label = "h365-tab",
                        ) { cur ->
                            when (cur) {
                                H365Tab.Home -> H365HomeTab(
                                    vault = vault,
                                    account = account,
                                    blurPosters = blurPosters,
                                    onToggleBlur = { scope.launch { vault.prefs.setBlurPosters(!blurPosters) } },
                                    onExit = {
                                        vault.clearImageMemoryCache()
                                        onExit()
                                    },
                                    onSearch = {
                                        pendingCatalogFocusSearch = true
                                        tab = H365Tab.Catalog
                                    },
                                    onReleases = { tab = H365Tab.Releases },
                                    onSignIn = { showSignIn = true },
                                    onOpen = openSeries,
                                    onOpenStub = openEntry,
                                    onLongPress = { stub, s, fromHistory -> quickTarget = Triple(stub, s, fromHistory) },
                                    onNotice = showNotice,
                                )
                                H365Tab.Catalog -> H365CatalogTab(
                                    vault = vault,
                                    pendingGenreId = pendingCatalogGenreId,
                                    onPendingGenreConsumed = { pendingCatalogGenreId = null },
                                    focusSearch = pendingCatalogFocusSearch,
                                    onFocusSearchConsumed = { pendingCatalogFocusSearch = false },
                                    onOpen = openSeries,
                                    onLongPress = { s -> quickTarget = Triple(s.h365Stub(), s, false) },
                                )
                                H365Tab.Releases -> H365ReleasesTab(
                                    vault = vault,
                                    onOpen = openSeries,
                                    onLongPress = { s -> quickTarget = Triple(s.h365Stub(), s, false) },
                                )
                                H365Tab.Lists -> H365ListsTab(
                                    vault = vault,
                                    account = account,
                                    onSignIn = { showSignIn = true },
                                    onSettings = { showSettings = true },
                                    onOpen = openEntry,
                                    onNotice = showNotice,
                                )
                            }
                        }
                    }
                }

                if (navStyle == NavBarStyle.Classic) {
                    Column(Modifier.fillMaxSize()) {
                        content(Modifier.weight(1f).fillMaxWidth())
                        H365BottomBar(current = tab, onSelect = { tab = it })
                    }
                } else {
                    Box(Modifier.fillMaxSize()) {
                        content(Modifier.fillMaxSize())
                        H365BottomBar(
                            current = tab,
                            onSelect = { tab = it },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    }
                }
            }

            // Toast overlay with optional Undo action
            var lastToast by remember { mutableStateOf(H365Toast("")) }
            if (toast != null) lastToast = toast!!
            AnimatedVisibility(
                visible = toast != null,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(horizontal = 20.dp)
                    .padding(bottom = if (activeDetail == null) bottomBarContentPadding(6.dp) else 28.dp)
                    .navigationBarsPadding(),
                enter = fadeIn(NfMotion.quickSpec()),
                exit = fadeOut(NfMotion.quickSpec()),
            ) {
                Row(
                    Modifier.clip(RoundedCornerShape(18.dp)).background(Nf.SurfaceHi)
                        .border(1.dp, Nf.Line, RoundedCornerShape(18.dp))
                        .padding(start = 16.dp, end = if (lastToast.onUndo != null) 10.dp else 16.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(lastToast.text, style = Type.Label, color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    lastToast.onUndo?.let { undo ->
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "Отменить", style = Type.Label, color = H365Rose,
                            modifier = Modifier.clip(CircleShape).background(H365Rose.copy(alpha = 0.16f))
                                .pressable(0.92f) { undo() }.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        quickTarget?.let { (stub, series, fromHistory) ->
            val sid = stub.id.toLongOrNull()
            H365QuickSheet(
                stub = stub,
                series = series,
                vault = vault,
                onDismiss = { quickTarget = null },
                onOpen = { if (sid != null) openEntry(sid, stub) },
                onSignIn = { showSignIn = true },
                onNotice = { showNotice(it, null) },
                onForgetHistory = if (fromHistory) ({ forgetHistoryWithUndo(stub.id) }) else null,
            )
        }
        if (showSignIn) {
            H365SignInSheet(vault = vault, onDismiss = { showSignIn = false })
        }
        if (showSettings) {
            H365SettingsSheet(
                vault = vault,
                onWipeRequest = { showWipeConfirm = true },
                onDismiss = { showSettings = false },
            )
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
