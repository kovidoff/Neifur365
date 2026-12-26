@file:OptIn(ExperimentalSharedTransitionApi::class)

package app.neifur

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.Role
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Home
import android.graphics.Color as AColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextOverflow
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import kotlin.math.roundToInt
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.neifur.data.a365.AccountState
import app.neifur.h365.H365RootScreen
import app.neifur.h365.h365ExitHandler
import app.neifur.seasonal.LocalWinterActive
import app.neifur.seasonal.NewYearCelebrationOverlay
import app.neifur.seasonal.WrappedScreen
import app.neifur.seasonal.celebrationTargetYear
import app.neifur.seasonal.isNewYearCelebration
import app.neifur.seasonal.isWinterUiActive
import app.neifur.ui.*
import kotlinx.coroutines.launch
import app.neifur.ui.screens.CatalogScreen
import app.neifur.ui.screens.DetailScreen
import app.neifur.ui.screens.DownloadsScreen
import app.neifur.ui.screens.HomeScreen
import app.neifur.ui.screens.LibraryScreen
import app.neifur.ui.screens.ScheduleScreen
import app.neifur.ui.screens.WatchNextScreen
import app.neifur.ui.screens.SettingsScreen
import app.neifur.ui.screens.SettingsSection
import app.neifur.ui.screens.SettingsSectionScreen
import app.neifur.ui.screens.WelcomeScreen
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate

class AppActivity : ComponentActivity() {
    private val reseatRunnable = Runnable {
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            show(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        splash.setKeepOnScreenCondition {
            container.onboardedState.value == null && !container.prefs.reads.failed.value
        }
        enableEdgeToEdge(SystemBarStyle.dark(AColor.TRANSPARENT), SystemBarStyle.dark(AColor.TRANSPARENT))
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)
        // Phones stay in portrait; tablets and unfolded screens rotate freely.
        requestedOrientation = if (resources.configuration.smallestScreenWidthDp < 600) {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
        if (savedInstanceState == null) takeOpenRequest(intent)
        setContent {
            val appearance by container.appearanceState.collectAsStateWithLifecycle()
            val labs by container.labsState.collectAsStateWithLifecycle()
            val winterEnabled by container.winterEnabledState.collectAsStateWithLifecycle()
            var today by remember { mutableStateOf(LocalDate.now()) }
            LifecycleResumeEffect(Unit) {
                today = LocalDate.now()
                onPauseOrDispose {}
            }
            val winterActive = remember(winterEnabled, labs.winterOverride, today) {
                isWinterUiActive(winterEnabled, labs.winterOverride, today = today)
            }
            val newYearMode = remember(winterActive, labs.newYearNightOverride, today) {
                isNewYearCelebration(labs.newYearNightOverride, today = today, winterActive = winterActive)
            }
            NeifurTheme(appearance, winterActive = winterActive, newYearMode = newYearMode, today = today) {
                val inkArgb = Nf.Ink.toArgb()
                SideEffect { window.decorView.setBackgroundColor(inkArgb) }
                val readError by container.prefs.reads.failed.collectAsStateWithLifecycle()
                if (readError) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.fillMaxSize().background(Nf.Ink), contentAlignment = Alignment.Center,
                    ) {
                        app.neifur.ui.EmptyState(
                            "Не удалось прочитать настройки",
                            "Проверьте свободное место и повторите попытку. Данные не сброшены.",
                            action = "Повторить",
                            onAction = container.prefs.reads::retry,
                        )
                    }
                } else AppRoot()
            }
        }
    }

    /**
     * Back from the landscape player, HyperOS can leave the gesture line where landscape had it (mid-screen). Hiding
     * and showing the navigation bar once, after the window is back in portrait, makes the system place it again.
     */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || !container.reseatBars) return
        container.reseatBars = false
        if (!app.neifur.core.isXiaomiDevice()) return
        // Only phones switch back from landscape player to portrait; tablets stay in their current orientation.
        if (resources.configuration.smallestScreenWidthDp >= 600) return
        // Once the rotation back to portrait has settled (the focus arrives a little before it does).
        window.decorView.removeCallbacks(reseatRunnable)
        window.decorView.postDelayed(reseatRunnable, 450)
    }

    override fun onDestroy() {
        window.decorView.removeCallbacks(reseatRunnable)
        super.onDestroy()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        takeOpenRequest(intent)
    }

    /** A tapped new-episode notification, download notification, or an Anime 365 link names where to go. */
    private fun takeOpenRequest(intent: android.content.Intent?) {
        if (intent?.getBooleanExtra(app.neifur.downloads.DownloadService.EXTRA_OPEN_DOWNLOADS, false) == true) {
            container.pendingDownloads.value = true
            intent.removeExtra(app.neifur.downloads.DownloadService.EXTRA_OPEN_DOWNLOADS)
            return
        }
        val fromAlert = intent?.getStringExtra(app.neifur.alerts.EpisodeAlerts.EXTRA_SERIES)
        if (fromAlert != null) {
            container.pendingOpen.value = fromAlert
            intent.removeExtra(app.neifur.alerts.EpisodeAlerts.EXTRA_SERIES)
            return
        }
        if (intent?.action == android.content.Intent.ACTION_VIEW) {
            val id = intent.dataString?.let { app.neifur.data.a365.SitePages.seriesId(it) }
            if (id != null) {
                container.pendingOpen.value = id.toString()
                intent.data = null
            }
        }
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector, val idleIcon: ImageVector)

private val tabs = listOf(
    Tab("home", "Главная", Icons.Rounded.Home, Icons.Outlined.Home),
    Tab("catalog", "Каталог", Icons.Rounded.Explore, Icons.Outlined.Explore),
    Tab("library", "Списки", Icons.Rounded.Bookmark, Icons.Outlined.BookmarkBorder),
    Tab("settings", "Настройки", Icons.Rounded.Settings, Icons.Outlined.Settings),
)

private fun tabIndex(route: String?) = tabs.indexOfFirst { it.route == route }

typealias OpenAnime = (stub: AnimeStub, origin: String) -> Unit

@Composable
private fun AppRoot() {
    val nav = rememberNavController()
    // Inside NavHost the lifecycle belongs to the destination and stops even on a normal pop.
    val hostLifecycle = LocalLifecycleOwner.current.lifecycle
    val container = LocalContext.current.container
    val scope = rememberCoroutineScope()
    val onboarded by container.onboardedState.collectAsStateWithLifecycle()
    val labs by container.labsState.collectAsStateWithLifecycle()
    val lists by container.lists.state.collectAsStateWithLifecycle()
    val account by container.account.state.collectAsStateWithLifecycle()
    val newYearSeenYear by container.newYearSeenYearState.collectAsStateWithLifecycle()
    val winterActive = LocalWinterActive.current
    val newYearMode = app.neifur.seasonal.LocalNewYearMode.current
    val today = app.neifur.seasonal.LocalTodayDate.current
    val targetYear = remember(today) { celebrationTargetYear(today) }
    var showNewYearModal by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(newYearMode, onboarded, newYearSeenYear, targetYear, labs.newYearNightOverride) {
        val seenYear = newYearSeenYear
        if (newYearMode && onboarded == true && seenYear != null && seenYear < targetYear) {
            showNewYearModal = true
            if (labs.newYearNightOverride == app.neifur.data.NewYearNightOverride.Auto) {
                container.prefs.setNewYearSeenYear(targetYear)
            }
        }
    }

    val openWrapped: (Boolean) -> Unit = { demo ->
        nav.navigate("wrapped?demo=$demo") { launchSingleTop = true }
    }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val open: OpenAnime = { stub, origin ->
        val curId = nav.currentBackStackEntry?.arguments?.getString("id")
        val curMal = curId?.removePrefix("mal:")?.toLongOrNull()?.takeIf { curId.startsWith("mal:") }
            ?: curId?.toLongOrNull()?.let { container.a365.peekSeries(it)?.myAnimeListId }
        val targetMal = stub.id.removePrefix("mal:").toLongOrNull()?.takeIf { stub.id.startsWith("mal:") }
            ?: stub.malId.takeIf { it > 0L }
        val sameTitle = curId == stub.id || (curMal != null && curMal > 0L && targetMal == curMal)
        if (!sameTitle) {
            container.remember(stub)
            nav.navigate("detail/${stub.id}?origin=${Uri.encode(origin)}")
        }
    }

    // Opening a title from a notification or link: wait for the welcome flow to be out of the way, then go there.
    val pending by container.pendingOpen.collectAsStateWithLifecycle()
    LaunchedEffect(pending, onboarded) {
        val id = pending ?: return@LaunchedEffect
        if (onboarded != true) return@LaunchedEffect
        container.pendingOpen.value = null
        if (nav.currentBackStackEntry?.arguments?.getString("id") != id) {
            nav.navigate("detail/$id?origin=notification")
        }
    }
    val openDownloads by container.pendingDownloads.collectAsStateWithLifecycle()
    val updateState by container.updateState.collectAsStateWithLifecycle()
    val hasUpdateBadge = updateState is app.neifur.core.UpdateCheckState.Available
    val h365Unlocked by container.h365.unlocked.collectAsStateWithLifecycle()
    val h365QuickEntry by container.h365.quickEntry.collectAsStateWithLifecycle()
    LaunchedEffect(openDownloads, onboarded) {
        if (!openDownloads || onboarded != true) return@LaunchedEffect
        container.pendingDownloads.value = false
        nav.navigate("downloads") { launchSingleTop = true }
    }

    var homeTop by rememberSaveable { mutableIntStateOf(0) }
    var catalogTop by rememberSaveable { mutableIntStateOf(0) }
    var listsTop by rememberSaveable { mutableIntStateOf(0) }
    var settingsTop by rememberSaveable { mutableIntStateOf(0) }
    var pendingCatalogFocusSearch by rememberSaveable { mutableStateOf(false) }
    var pendingCatalogQuery by remember { mutableStateOf<app.neifur.ui.screens.CatalogQuery?>(null) }
    var activeTab by rememberSaveable { mutableStateOf("home") }
    if (route != null && tabs.any { it.route == route }) {
        activeTab = route
    }

    SharedTransitionLayout {
        val backdrop = rememberBackdrop()
        CompositionLocalProvider(LocalSharedScope provides this) {
            Box(Modifier.fillMaxSize().background(Nf.Ink)) {
                NavHost(
                    nav, startDestination = "home",
                    modifier = Modifier.recordBackdrop(backdrop),
                    // Tabs glide sideways; push screens slide cleanly over opaque screens underneath;
                    // detail overlays an opaque tab underneath so closing never dips to black.
                    enterTransition = {
                        val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                        if (dir != 0) slideInHorizontally(tween(280, easing = NfMotion.EaseStandard)) { dir * it / 8 } + fadeIn(tween(220, 30))
                        else fadeIn(tween(240, easing = NfMotion.EaseStandard))
                    },
                    exitTransition = {
                        val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                        when {
                            dir != 0 -> slideOutHorizontally(tween(280, easing = NfMotion.EaseStandard)) { -dir * it / 8 } + fadeOut(tween(160))
                            isPushScreen(targetState.destination.route) -> stepBack()
                            else -> fadeOut(tween(1, delayMillis = 240))
                        }
                    },
                    popEnterTransition = {
                        val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                        when {
                            dir != 0 -> slideInHorizontally(tween(280, easing = NfMotion.EaseStandard)) { dir * it / 8 } + fadeIn(tween(220, 30))
                            isPushScreen(initialState.destination.route) -> stepForward()
                            else -> EnterTransition.None
                        }
                    },
                    popExitTransition = {
                        val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                        if (dir != 0) slideOutHorizontally(tween(280, easing = NfMotion.EaseStandard)) { -dir * it / 8 } + fadeOut(tween(160))
                        else fadeOut(tween(230, easing = NfMotion.EaseStandard))
                    },
                ) {
                    composable("home") {
                        CompositionLocalProvider(LocalNavAnimScope provides this) {
                            HomeScreen(
                                open,
                                scrollTopSignal = homeTop,
                                onSearch = { pendingCatalogFocusSearch = true; nav.openCatalogTab() },
                                onDownloads = { nav.navigate("downloads") { launchSingleTop = true } },
                                onSchedule = { nav.navigate("schedule") { launchSingleTop = true } },
                                onWatchNext = { nav.navigate("watch-next") { launchSingleTop = true } },
                                onOpenWrapped = { openWrapped(false) },
                            )
                        }
                    }
                    composable("catalog") {
                        CompositionLocalProvider(LocalNavAnimScope provides this) {
                            CatalogScreen(
                                open,
                                scrollTopSignal = catalogTop,
                                focusSearch = pendingCatalogFocusSearch,
                                onFocusSearchConsumed = { pendingCatalogFocusSearch = false },
                                pendingQuery = pendingCatalogQuery,
                                onPendingQueryConsumed = { pendingCatalogQuery = null },
                                onSchedule = { nav.navigate("schedule") { launchSingleTop = true } },
                            )
                        }
                    }
                    composable("library") {
                        CompositionLocalProvider(LocalNavAnimScope provides this) {
                            LibraryScreen(
                                open,
                                scrollTopSignal = listsTop,
                                onDownloads = { nav.navigate("downloads") { launchSingleTop = true } },
                                onOpenGenre = { gid ->
                                    pendingCatalogQuery = app.neifur.ui.screens.CatalogQuery(genreIds = setOf(gid))
                                    nav.openCatalogTab()
                                },
                                onOpenWrapped = { openWrapped(false) },
                            )
                        }
                    }
                    composable("settings") {
                        SettingsScreen(
                            onOpenSection = { s -> nav.navigate("settings/${s.route}") { launchSingleTop = true } },
                            onOpenGenre = { gid ->
                                pendingCatalogQuery = app.neifur.ui.screens.CatalogQuery(genreIds = setOf(gid))
                                nav.openCatalogTab()
                            },
                            onOpenWrapped = { openWrapped(false) },
                            scrollTopSignal = settingsTop,
                        )
                    }
                    composable(
                        "settings/{section}",
                        arguments = listOf(navArgument("section") { type = NavType.StringType }),
                        enterTransition = { pushEnter() },
                        exitTransition = { pushExit(targetState.destination.route) },
                        popEnterTransition = { pushPopEnter(initialState.destination.route) },
                        popExitTransition = { pushPopExit() },
                    ) { e ->
                        val section = SettingsSection.of(e.arguments?.getString("section"))
                        val owner = remember(e) { runCatching { nav.getBackStackEntry("settings") }.getOrElse { e } }
                        if (section != null) SettingsSectionScreen(
                            section,
                            owner = owner,
                            onDownloads = { nav.navigate("downloads") { launchSingleTop = true } },
                            onOpenSection = { s -> if (s != section) nav.navigate("settings/${s.route}") { launchSingleTop = true } },
                            onOpenWrapped = openWrapped,
                            onShowNewYear = {
                                showNewYearModal = true
                            },
                            onOpenH365 = { nav.navigate("h365") { launchSingleTop = true } },
                            onBack = { nav.popBackStack() },
                        )
                        else LaunchedEffect(Unit) { nav.popBackStack() }
                    }
                    composable(
                        "wrapped?demo={demo}",
                        arguments = listOf(navArgument("demo") { type = NavType.BoolType; defaultValue = false }),
                        enterTransition = {
                            fadeIn(tween(260, easing = NfMotion.EaseStandard)) +
                                scaleIn(tween(300, easing = NfMotion.EaseEmphasized), initialScale = 0.96f)
                        },
                        exitTransition = { fadeOut(tween(180)) },
                        popEnterTransition = { EnterTransition.None },
                        popExitTransition = {
                            fadeOut(tween(220, easing = NfMotion.EaseStandard)) +
                                scaleOut(tween(240, easing = NfMotion.EaseStandard), targetScale = 0.95f)
                        },
                    ) { e ->
                        val demo = e.arguments?.getBoolean("demo") == true
                        WrappedScreen(
                            demoMode = demo,
                            onOpenAnime = { stub -> open(stub, "wrapped") },
                            onClose = { nav.popBackStack() },
                        )
                    }
                    composable(
                        "downloads",
                        enterTransition = { pushEnter() },
                        exitTransition = { pushExit(targetState.destination.route) },
                        popEnterTransition = { pushPopEnter(initialState.destination.route) },
                        popExitTransition = { pushPopExit() },
                    ) {
                        DownloadsScreen(open = open, onBack = { nav.popBackStack() })
                    }
                    composable(
                        "h365",
                        enterTransition = { fadeIn(tween(220, easing = NfMotion.EaseStandard)) },
                        exitTransition = { fadeOut(tween(180)) },
                        popEnterTransition = { fadeIn(tween(180)) },
                        popExitTransition = { fadeOut(tween(200, easing = NfMotion.EaseStandard)) },
                    ) { h365Entry ->
                        val exit = remember(nav, h365Entry) {
                            h365ExitHandler(
                                isCurrent = { nav.currentBackStackEntry === h365Entry },
                                pop = { nav.popBackStack() },
                            )
                        }
                        H365RootScreen(hostLifecycle, onExit = exit)
                    }
                    composable(
                        "schedule",
                        enterTransition = { pushEnter() },
                        exitTransition = { pushExit(targetState.destination.route) },
                        popEnterTransition = { pushPopEnter(initialState.destination.route) },
                        popExitTransition = { pushPopExit() },
                    ) {
                        CompositionLocalProvider(LocalNavAnimScope provides this) {
                            ScheduleScreen(open, onBack = { nav.popBackStack() })
                        }
                    }
                    composable(
                        "watch-next",
                        enterTransition = { pushEnter() },
                        exitTransition = { pushExit(targetState.destination.route) },
                        popEnterTransition = { pushPopEnter(initialState.destination.route) },
                        popExitTransition = { pushPopExit() },
                    ) {
                        CompositionLocalProvider(LocalNavAnimScope provides this) {
                            WatchNextScreen(open, onBack = { nav.popBackStack() })
                        }
                    }
                    composable(
                        "detail/{id}?origin={origin}",
                        arguments = listOf(
                            navArgument("id") { type = NavType.StringType },
                            navArgument("origin") { type = NavType.StringType; defaultValue = "" },
                        ),
                        enterTransition = { fadeIn(tween(240, easing = NfMotion.EaseStandard)) },
                        exitTransition = { fadeOut(tween(1, delayMillis = 240)) },
                        popEnterTransition = { EnterTransition.None },
                        popExitTransition = {
                            scaleOut(tween(280, easing = NfMotion.EaseStandard), targetScale = 0.94f) +
                                fadeOut(tween(230, easing = NfMotion.EaseStandard))
                        },
                    ) { e ->
                        CompositionLocalProvider(LocalNavAnimScope provides this) {
                            DetailScreen(
                                id = e.arguments?.getString("id").orEmpty(),
                                origin = e.arguments?.getString("origin").orEmpty(),
                                open = open,
                                onOpenGenre = { genreId ->
                                    pendingCatalogQuery = app.neifur.ui.screens.CatalogQuery(genreIds = setOf(genreId))
                                    nav.openCatalogTab()
                                },
                                onOpenStudio = { st ->
                                    pendingCatalogQuery = app.neifur.ui.screens.CatalogQuery(studioId = st.id, studioName = st.name)
                                    nav.openCatalogTab()
                                },
                                onBack = { nav.popBackStack() },
                            )
                        }
                    }
                }

                val navBarStyle = LocalAppearance.current.navBar
                AnimatedVisibility(
                    visible = route == null || tabs.any { it.route == route },
                    enter = slideInVertically(tween(240, easing = NfMotion.EaseEmphasized)) { it } + fadeIn(tween(180)),
                    exit = slideOutVertically(tween(180, easing = NfMotion.EaseStandard)) { it } + fadeOut(tween(140)),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    val selectTab: (String) -> Unit = { target ->
                        if (route == target) {
                            when (target) {
                                "home" -> homeTop++
                                "catalog" -> catalogTop++
                                "library" -> listsTop++
                                "settings" -> settingsTop++
                            }
                        } else {
                            nav.switchTab(target)
                        }
                    }
                    val settingsLongPress: (() -> Unit)? = if (h365Unlocked && h365QuickEntry) {
                        { nav.navigate("h365") { launchSingleTop = true } }
                    } else null
                    // Only the bars see the backdrop: glass inside the recorded content would have to draw itself.
                    CompositionLocalProvider(LocalBackdrop provides backdrop) {
                        when (navBarStyle) {
                            NavBarStyle.Floating -> BottomBar(activeTab, settingsBadge = hasUpdateBadge, onSettingsLongPress = settingsLongPress, onSelect = selectTab)
                            NavBarStyle.Classic -> ClassicBottomBar(activeTab, settingsBadge = hasUpdateBadge, onSettingsLongPress = settingsLongPress, onSelect = selectTab)
                        }
                    }
                }

                // Shown only when onboarding is genuinely active; normal launches reveal Home immediately behind the system splash.
                var showWelcome by rememberSaveable { mutableStateOf(false) }
                if (onboarded == false) showWelcome = true
                AnimatedVisibility(
                    visible = onboarded == false && showWelcome,
                    enter = fadeIn(tween(240)),
                    exit = fadeOut(tween(420, easing = NfMotion.EaseStandard)) + scaleOut(tween(480, easing = NfMotion.EaseEmphasized), targetScale = 1.06f),
                ) {
                    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) {}) {
                        WelcomeScreen()
                    }
                }

                val canOpenWrappedFromModal = winterActive && lists.loaded && lists.titles.isNotEmpty()
                NewYearCelebrationOverlay(
                    visible = showNewYearModal && onboarded == true,
                    year = targetYear,
                    profileName = (account as? AccountState.SignedIn)?.profile?.name,
                    canOpenWrapped = canOpenWrappedFromModal,
                    onOpenWrapped = {
                        showNewYearModal = false
                        openWrapped(false)
                    },
                    onDismiss = { showNewYearModal = false },
                )
            }
        }
    }
}

private fun NavHostController.switchTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

/** Navigates to Catalog for an explicit query, popping Detail screens on top if Catalog is in the back stack. */
private fun NavHostController.openCatalogTab() {
    if (!popBackStack("catalog", inclusive = false)) {
        navigate("catalog") {
            popUpTo(graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = false
        }
    }
}

/** +1 when moving to a tab on the right, -1 to the left, 0 when it is not a tab-to-tab move. */
private fun tabDirection(from: String?, to: String?): Int {
    val a = tabIndex(from)
    val b = tabIndex(to)
    return if (a < 0 || b < 0 || a == b) 0 else if (b > a) 1 else -1
}

private fun isPushScreen(route: String?): Boolean =
    route == "downloads" || route == "schedule" || route == "watch-next" || route == "h365" || route?.startsWith("settings/") == true

// Pushed screens come in over the one underneath, which steps back and dims: the stack has visible depth.
private fun pushEnter(): EnterTransition =
    slideInHorizontally(tween(400, easing = NfMotion.EaseEmphasized)) { it / 3 } + fadeIn(tween(200, easing = NfMotion.EaseStandard))

private fun stepBack(): ExitTransition =
    slideOutHorizontally(tween(400, easing = NfMotion.EaseEmphasized)) { -it / 8 } +
        scaleOut(tween(400, easing = NfMotion.EaseEmphasized), targetScale = 0.95f) +
        fadeOut(tween(400, easing = NfMotion.EaseEmphasized), targetAlpha = 0.35f)

private fun stepForward(): EnterTransition =
    slideInHorizontally(tween(340, easing = NfMotion.EaseEmphasized)) { -it / 8 } +
        scaleIn(tween(340, easing = NfMotion.EaseEmphasized), initialScale = 0.95f) +
        fadeIn(tween(340, easing = NfMotion.EaseEmphasized), initialAlpha = 0.35f)

private fun pushExit(targetRoute: String?): ExitTransition =
    if (isPushScreen(targetRoute)) stepBack() else fadeOut(tween(1, delayMillis = 240))

private fun pushPopEnter(fromRoute: String?): EnterTransition =
    if (isPushScreen(fromRoute)) stepForward() else EnterTransition.None

private fun pushPopExit(): ExitTransition =
    slideOutHorizontally(tween(340, easing = NfMotion.EaseEmphasized)) { it / 3 } + fadeOut(tween(220, 40, NfMotion.EaseStandard))

/**
 * The highlight behind the open tab. Its leading edge runs ahead and the trailing one catches up, so it stretches
 * like a drop on the way and settles back to its slot. Edges are fractions of the bar's width.
 */
private class TabHighlight(val left: () -> Float, val right: () -> Float)

@Composable
private fun rememberTabHighlight(selected: Int, slotLeft: (Float) -> Float, slotRight: (Float) -> Float): TabHighlight {
    val lead by animateFloatAsState(selected.toFloat(), spring(dampingRatio = 0.86f, stiffness = 560f), label = "tab-lead")
    val trail by animateFloatAsState(selected.toFloat(), spring(dampingRatio = 0.92f, stiffness = 230f), label = "tab-trail")
    return TabHighlight({ slotLeft(minOf(lead, trail)) }, { slotRight(maxOf(lead, trail)) })
}

private fun Modifier.drawTabHighlight(h: TabHighlight, accent: Color, accentEnd: Color, insetX: Float = 0f): Modifier = drawBehind {
    val l = h.left() * size.width + insetX
    val r = h.right() * size.width - insetX
    if (r <= l) return@drawBehind
    val round = CornerRadius(size.height / 2)
    drawRoundRect(
        Brush.horizontalGradient(listOf(accent.copy(alpha = 0.30f), accentEnd.copy(alpha = 0.20f)), l, r),
        Offset(l, 0f), Size(r - l, size.height), round,
    )
}

/** Outlined at rest, filled when open, with a small hop as the tab is picked. */
@Composable
private fun TabIcon(tab: Tab, selected: Boolean, tint: Color, modifier: Modifier, badge: Boolean = false) {
    val hop = remember { Animatable(1f) }
    var was by remember { mutableStateOf(selected) }
    LaunchedEffect(selected) {
        if (selected && !was) {
            hop.snapTo(0.72f)
            hop.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 480f))
        }
        was = selected
    }
    Box {
        Icon(if (selected) tab.icon else tab.idleIcon, tab.label, tint = tint, modifier = modifier.graphicsLayer { scaleX = hop.value; scaleY = hop.value })
        if (badge) Box(
            Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-2).dp)
                .size(7.dp).clip(CircleShape).background(Nf.Mint)
                .border(1.dp, Nf.Ink, CircleShape),
        )
    }
}

/** Opens the tab; holding "Настройки" runs [onSettingsLongPress] when there is one. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Modifier.tabClick(
    tab: Tab, selected: Boolean, haptics: NfHaptics, onSettingsLongPress: (() -> Unit)?, onSelect: (String) -> Unit,
): Modifier = combinedClickable(
    remember { MutableInteractionSource() }, indication = null, role = Role.Tab,
    onLongClick = onSettingsLongPress?.takeIf { tab.route == "settings" }?.let { hold -> { haptics.confirm(); hold() } },
    onClick = { if (!selected) haptics.tick(); onSelect(tab.route) },
).semantics { this.selected = selected }

/**
 * Floating glass capsule. The selected slot grows to fit its label (weights animate) while the bar itself never
 * changes size; the page dissolves into the background underneath instead of being cut by the capsule.
 */
@Composable
private fun BottomBar(
    current: String,
    settingsBadge: Boolean = false,
    onSettingsLongPress: (() -> Unit)? = null,
    onSelect: (String) -> Unit,
) {
    val sel = tabIndex(current).coerceAtLeast(0)
    val haptics = rememberNfHaptics()
    val layout = rememberScreenLayout()
    val weights = tabs.indices.map { i ->
        animateFloatAsState(if (i == sel) 2.1f else 1f, NfMotion.SpringGentle, label = "w$i").value
    }
    val sum = weights.sum()
    fun left(i: Int) = weights.take(i).sum() / sum
    fun between(at: Float, edge: (Int) -> Float): Float {
        val i = at.toInt().coerceIn(0, tabs.lastIndex)
        val next = (i + 1).coerceAtMost(tabs.lastIndex)
        return edge(i) + (edge(next) - edge(i)) * (at - i).coerceIn(0f, 1f)
    }
    val highlight = rememberTabHighlight(sel, { between(it, ::left) }, { p -> between(p) { left(it) + weights[it] / sum } })
    val ink = Nf.Ink
    Box(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to ink.copy(alpha = 0f), 0.62f to ink.copy(alpha = 0.72f), 1f to ink)),
        contentAlignment = Alignment.TopCenter,
    ) {
        Row(
            Modifier.padding(top = 26.dp).navigationBarsPadding()
                .padding(start = layout.horizontalPadding, end = layout.horizontalPadding, bottom = 14.dp)
                .widthIn(max = 460.dp).fillMaxWidth().height(62.dp)
                .shadow(24.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
                .glass(CircleShape).litEdge(CircleShape)
                .padding(6.dp)
                .drawTabHighlight(highlight, Nf.Violet, Nf.AccentEnd),
        ) {
            tabs.forEachIndexed { i, tab ->
                val selected = i == sel
                val tint by animateColorAsState(if (selected) Nf.Violet else Nf.TextDim, NfMotion.colorSpec(), label = "tint")
                Row(
                    Modifier.weight(weights[i]).fillMaxHeight().clip(CircleShape)
                        .tabClick(tab, selected, haptics, onSettingsLongPress, onSelect)
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    TabIcon(tab, selected, tint, Modifier.size(22.dp), badge = settingsBadge && tab.route == "settings")
                    AnimatedVisibility(
                        selected,
                        enter = expandHorizontally(tween(280, easing = NfMotion.EaseEmphasized)) + fadeIn(tween(200, 80)),
                        exit = shrinkHorizontally(tween(200, easing = NfMotion.EaseStandard)) + fadeOut(tween(100)),
                    ) {
                        Row {
                            Spacer(Modifier.width(8.dp))
                            Text(tab.label, style = Type.Label, color = Nf.Text, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
                        }
                    }
                }
            }
        }
    }
}

/** Docked full-width glass bar without overlapping content corners. */
@Composable
private fun ClassicBottomBar(
    current: String,
    settingsBadge: Boolean = false,
    onSettingsLongPress: (() -> Unit)? = null,
    onSelect: (String) -> Unit,
) {
    val sel = tabIndex(current).coerceAtLeast(0)
    val haptics = rememberNfHaptics()
    val n = tabs.size
    val highlight = rememberTabHighlight(sel, { it / n }, { (it + 1f) / n })
    Column(
        Modifier.fillMaxWidth()
            .glass(androidx.compose.ui.graphics.RectangleShape)
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)),
    ) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nf.Line.copy(alpha = 0.75f)))
        BoxWithConstraints(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp)) {
            val inset = with(LocalDensity.current) { ((maxWidth / n - 56.dp) / 2).coerceAtLeast(0.dp).toPx() }
            Box(Modifier.padding(top = 7.dp).fillMaxWidth().height(30.dp).drawTabHighlight(highlight, Nf.Violet, Nf.AccentEnd, inset))
            Row(Modifier.fillMaxSize()) {
                tabs.forEachIndexed { i, tab ->
                    val selected = i == sel
                    val tint by animateColorAsState(if (selected) Nf.Violet else Nf.TextDim, NfMotion.colorSpec(), label = "c-tint")
                    Column(
                        Modifier.weight(1f).fillMaxHeight()
                            .tabClick(tab, selected, haptics, onSettingsLongPress, onSelect)
                            .padding(top = 7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(Modifier.height(30.dp), contentAlignment = Alignment.Center) { TabIcon(tab, selected, tint, Modifier.size(21.dp), badge = settingsBadge && tab.route == "settings") }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            tab.label,
                            style = Type.Caption.copy(fontSize = 11.sp),
                            color = if (selected) Nf.Text else Nf.TextMute,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
