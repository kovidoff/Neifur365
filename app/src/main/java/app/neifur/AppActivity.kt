@file:OptIn(ExperimentalSharedTransitionApi::class)

package app.neifur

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

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("home", "Главная", Icons.Rounded.Home),
    Tab("catalog", "Каталог", Icons.Rounded.Explore),
    Tab("library", "Списки", Icons.Rounded.Bookmark),
    Tab("settings", "Настройки", Icons.Rounded.Settings),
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
        CompositionLocalProvider(LocalSharedScope provides this) {
            Box(Modifier.fillMaxSize().background(Nf.Ink)) {
                NavHost(
                    nav, startDestination = "home",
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
                            isPushScreen(targetState.destination.route) -> slideOutHorizontally(tween(300, easing = NfMotion.EaseEmphasized)) { -it / 10 }
                            else -> fadeOut(tween(1, delayMillis = 240))
                        }
                    },
                    popEnterTransition = {
                        val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                        when {
                            dir != 0 -> slideInHorizontally(tween(280, easing = NfMotion.EaseStandard)) { dir * it / 8 } + fadeIn(tween(220, 30))
                            isPushScreen(initialState.destination.route) -> slideInHorizontally(tween(300, easing = NfMotion.EaseEmphasized)) { -it / 10 }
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
                    when (navBarStyle) {
                        NavBarStyle.Floating -> BottomBar(activeTab, settingsBadge = hasUpdateBadge, onSettingsLongPress = settingsLongPress, onSelect = selectTab)
                        NavBarStyle.Classic -> ClassicBottomBar(activeTab, settingsBadge = hasUpdateBadge, onSettingsLongPress = settingsLongPress, onSelect = selectTab)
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

private fun pushEnter(): EnterTransition =
    slideInHorizontally(tween(300, easing = NfMotion.EaseEmphasized)) { it / 4 } + fadeIn(tween(220, easing = NfMotion.EaseStandard))

private fun pushExit(targetRoute: String?): ExitTransition =
    if (isPushScreen(targetRoute)) slideOutHorizontally(tween(300, easing = NfMotion.EaseEmphasized)) { -it / 10 }
    else fadeOut(tween(1, delayMillis = 240))

private fun pushPopEnter(fromRoute: String?): EnterTransition =
    if (isPushScreen(fromRoute)) slideInHorizontally(tween(300, easing = NfMotion.EaseEmphasized)) { -it / 10 }
    else EnterTransition.None

private fun pushPopExit(): ExitTransition =
    slideOutHorizontally(tween(280, easing = NfMotion.EaseEmphasized)) { it / 3 } + fadeOut(tween(200, 40, NfMotion.EaseStandard))

/**
 * Fixed-width pill. The selected slot grows to fit its label (weights animate), and a single highlight slides
 * between slots on its own spring, so the bar never changes size or shifts sideways.
 */
@OptIn(ExperimentalFoundationApi::class)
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
    val pos by animateFloatAsState(sel.toFloat(), NfMotion.SpringGentle, label = "pos")
    BoxWithConstraints(
        Modifier.navigationBarsPadding()
            .padding(start = layout.horizontalPadding, end = layout.horizontalPadding, bottom = 14.dp)
            .widthIn(max = 460.dp).fillMaxWidth().height(62.dp)
            .shadow(28.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(CircleShape).background(Nf.Glass).border(1.dp, Nf.GlassBorder, CircleShape)
            .padding(6.dp)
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
                .clip(CircleShape).background(Nf.Violet.copy(alpha = 0.2f))
        )
        Row(Modifier.fillMaxSize()) {
            tabs.forEachIndexed { i, tab ->
                val selected = i == sel
                val tint by animateColorAsState(if (selected) Nf.Violet else Nf.TextMute, NfMotion.colorSpec(), label = "tint")
                val iconScale by animateFloatAsState(if (selected) 1f else 0.92f, NfMotion.SpringSnappy, label = "is")
                Row(
                    Modifier.weight(weights[i]).fillMaxHeight().clip(CircleShape)
                        .then(
                            if (tab.route == "settings" && onSettingsLongPress != null) {
                                Modifier.combinedClickable(
                                    remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { if (!selected) haptics.tick(); onSelect(tab.route) },
                                    onLongClick = { haptics.confirm(); onSettingsLongPress() },
                                )
                            } else {
                                Modifier.clickable(remember { MutableInteractionSource() }, indication = null) {
                                    if (!selected) haptics.tick()
                                    onSelect(tab.route)
                                }
                            },
                        )
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box {
                        Icon(tab.icon, tab.label, tint = tint, modifier = Modifier.size(22.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale })
                        if (tab.route == "settings" && settingsBadge) {
                            Box(
                                Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-2).dp)
                                    .size(7.dp).clip(CircleShape).background(Nf.Mint)
                                    .border(1.dp, Nf.Ink, CircleShape),
                            )
                        }
                    }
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

/** Docked full-width bottom navigation bar without overlapping content corners. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ClassicBottomBar(
    current: String,
    settingsBadge: Boolean = false,
    onSettingsLongPress: (() -> Unit)? = null,
    onSelect: (String) -> Unit,
) {
    val sel = tabIndex(current).coerceAtLeast(0)
    val haptics = rememberNfHaptics()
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
            tabs.forEachIndexed { i, tab ->
                val selected = i == sel
                val tint by animateColorAsState(if (selected) Nf.Violet else Nf.TextMute, NfMotion.colorSpec(), label = "c-tint")
                val pillBg by animateColorAsState(
                    if (selected) Nf.Violet.copy(alpha = 0.18f) else Color.Transparent,
                    NfMotion.colorSpec(),
                    label = "c-pill",
                )
                val iconScale by animateFloatAsState(if (selected) 1.04f else 0.94f, NfMotion.SpringSnappy, label = "c-scale")
                Column(
                    Modifier.weight(1f).fillMaxHeight().clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                        .then(
                            if (tab.route == "settings" && onSettingsLongPress != null) {
                                Modifier.combinedClickable(
                                    remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { if (!selected) haptics.tick(); onSelect(tab.route) },
                                    onLongClick = { haptics.confirm(); onSettingsLongPress() },
                                )
                            } else {
                                Modifier.clickable(remember { MutableInteractionSource() }, indication = null) {
                                    if (!selected) haptics.tick()
                                    onSelect(tab.route)
                                }
                            },
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier.width(52.dp).height(30.dp).clip(CircleShape).background(pillBg),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box {
                            Icon(
                                tab.icon,
                                tab.label,
                                tint = tint,
                                modifier = Modifier.size(21.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                            )
                            if (tab.route == "settings" && settingsBadge) {
                                Box(
                                    Modifier.align(Alignment.TopEnd).offset(x = 3.dp, y = (-2).dp)
                                        .size(7.dp).clip(CircleShape).background(Nf.Mint)
                                        .border(1.dp, Nf.Surface, CircleShape),
                                )
                            }
                        }
                    }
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
