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
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.animation.core.animateFloatAsState
import kotlin.math.roundToInt
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.neifur.ui.*
import app.neifur.ui.screens.CatalogScreen
import app.neifur.ui.screens.DetailScreen
import app.neifur.ui.screens.DownloadsScreen
import app.neifur.ui.screens.HomeScreen
import app.neifur.ui.screens.LibraryScreen
import app.neifur.ui.screens.ScheduleScreen
import app.neifur.ui.screens.SettingsScreen
import app.neifur.ui.screens.SettingsSection
import app.neifur.ui.screens.SettingsSectionScreen
import app.neifur.ui.screens.WelcomeScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val reseatRunnable = Runnable {
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
            show(androidx.core.view.WindowInsetsCompat.Type.navigationBars())
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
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
        setContent { NeifurTheme { AppRoot() } }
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
    val container = LocalContext.current.container
    // null while DataStore loads: the screen stays ink instead of flashing Home before the welcome flow.
    val onboarded by container.prefs.onboarded.collectAsStateWithLifecycle(null)
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val open: OpenAnime = { stub, origin ->
        if (nav.currentBackStackEntry?.arguments?.getString("id") != stub.id) {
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
    LaunchedEffect(openDownloads, onboarded) {
        if (!openDownloads || onboarded != true) return@LaunchedEffect
        container.pendingDownloads.value = false
        nav.navigate("downloads") { launchSingleTop = true }
    }

    var homeTop by remember { mutableIntStateOf(0) }
    var catalogTop by remember { mutableIntStateOf(0) }
    var listsTop by remember { mutableIntStateOf(0) }
    var catalogFocusSearch by remember { mutableStateOf(false) }
    var pendingCatalogQuery by remember { mutableStateOf<app.neifur.ui.screens.CatalogQuery?>(null) }

    SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedScope provides this) {
            Box(Modifier.fillMaxSize().background(Nf.Ink)) {
                NavHost(
                    nav, startDestination = "home",
                    // Tabs glide sideways; push screens (Settings/Downloads/Schedule) slide with parallax;
                    // title detail pages keep the screen beneath still so the shared poster lands pixel-exact.
                    enterTransition = {
                        val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                        if (dir != 0) slideInHorizontally(tween(360, easing = FluidEasing)) { dir * it / 7 } + fadeIn(tween(260, 50))
                        else fadeIn(tween(340, easing = FluidEasing))
                    },
                    exitTransition = {
                        val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                        when {
                            dir != 0 -> slideOutHorizontally(tween(360, easing = FluidEasing)) { -dir * it / 7 } + fadeOut(tween(180))
                            isPushScreen(targetState.destination.route) -> slideOutHorizontally(tween(380, easing = FluidEasing)) { -it / 7 } + fadeOut(tween(300, easing = FluidEasing))
                            else -> fadeOut(tween(320, easing = FluidEasing))
                        }
                    },
                    popEnterTransition = {
                        val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                        when {
                            dir != 0 -> slideInHorizontally(tween(360, easing = FluidEasing)) { dir * it / 7 } + fadeIn(tween(260, 50))
                            isPushScreen(initialState.destination.route) -> slideInHorizontally(tween(400, easing = FluidEasing)) { -it / 7 } + fadeIn(tween(340, easing = FluidEasing))
                            else -> fadeIn(tween(380, easing = FluidEasing))
                        }
                    },
                    popExitTransition = {
                        val dir = tabDirection(initialState.destination.route, targetState.destination.route)
                        if (dir != 0) slideOutHorizontally(tween(360, easing = FluidEasing)) { -dir * it / 7 } + fadeOut(tween(180))
                        else fadeOut(tween(360, easing = FluidEasing))
                    },
                ) {
                    composable("home") {
                        CompositionLocalProvider(LocalNavAnimScope provides this) {
                            HomeScreen(
                                open,
                                scrollTopSignal = homeTop,
                                onSearch = { catalogFocusSearch = true; nav.openCatalogTab() },
                                onDownloads = { nav.navigate("downloads") { launchSingleTop = true } },
                                onSchedule = { nav.navigate("schedule") { launchSingleTop = true } },
                            )
                        }
                    }
                    composable("catalog") {
                        CompositionLocalProvider(LocalNavAnimScope provides this) {
                            CatalogScreen(
                                open,
                                focusSearch = catalogFocusSearch,
                                onSearchFocused = { catalogFocusSearch = false },
                                scrollTopSignal = catalogTop,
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
                            onBack = { nav.popBackStack() },
                        )
                        else LaunchedEffect(Unit) { nav.popBackStack() }
                    }
                    composable(
                        "downloads",
                        enterTransition = { pushEnter() },
                        exitTransition = { pushExit(targetState.destination.route) },
                        popEnterTransition = { pushPopEnter(initialState.destination.route) },
                        popExitTransition = { pushPopExit() },
                    ) {
                        DownloadsScreen(onBack = { nav.popBackStack() })
                    }
                    composable(
                        "schedule",
                        enterTransition = { pushEnter() },
                        exitTransition = { pushExit(targetState.destination.route) },
                        popEnterTransition = { pushPopEnter(initialState.destination.route) },
                        popExitTransition = { pushPopExit() },
                    ) {
                        ScheduleScreen(open, onBack = { nav.popBackStack() })
                    }
                    composable(
                        "detail/{id}?origin={origin}",
                        arguments = listOf(
                            navArgument("id") { type = NavType.StringType },
                            navArgument("origin") { type = NavType.StringType; defaultValue = "" },
                        ),
                        enterTransition = { fadeIn(tween(340, easing = FluidEasing)) },
                        exitTransition = { fadeOut(tween(320, easing = FluidEasing)) },
                        popEnterTransition = { fadeIn(tween(380, easing = FluidEasing)) },
                        popExitTransition = {
                            scaleOut(tween(420, easing = FluidEasing), targetScale = 0.91f) +
                                fadeOut(tween(360, easing = FluidEasing))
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

                AnimatedVisibility(
                    visible = route == null || tabs.any { it.route == route },
                    enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(),
                    exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(160)),
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    BottomBar(route ?: "home") { target ->
                        if (route == target) {
                            when (target) {
                                "home" -> homeTop++
                                "catalog" -> catalogTop++
                                "library" -> listsTop++
                            }
                        } else {
                            nav.switchTab(target)
                        }
                    }
                }

                // The welcome flow sits over the app, so Home is already loaded underneath when it lifts away.
                AnimatedVisibility(
                    visible = onboarded != true,
                    enter = fadeIn(tween(300)),
                    exit = fadeOut(tween(520, easing = FastOutSlowInEasing)) + scaleOut(tween(620, easing = FastOutSlowInEasing), targetScale = 1.08f),
                ) {
                    // Swallows touches on empty areas, so nothing reaches the app underneath while it is covered.
                    Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) {}) {
                        // Once shown, the welcome stays composed through its own exit fade instead of swapping to the placeholder.
                        var welcomed by remember { mutableStateOf(false) }
                        if (onboarded == false) welcomed = true
                        if (welcomed) WelcomeScreen() else Box(Modifier.fillMaxSize().background(Nf.Ink))
                    }
                }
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
    route == "downloads" || route == "schedule" || route?.startsWith("settings/") == true

private fun pushEnter(): EnterTransition =
    slideInHorizontally(tween(380, easing = FluidEasing)) { it / 3 } + fadeIn(tween(280, easing = FluidEasing))

private fun pushExit(targetRoute: String?): ExitTransition =
    if (isPushScreen(targetRoute)) slideOutHorizontally(tween(380, easing = FluidEasing)) { -it / 7 } + fadeOut(tween(300, easing = FluidEasing))
    else fadeOut(tween(320, easing = FluidEasing))

private fun pushPopEnter(fromRoute: String?): EnterTransition =
    if (isPushScreen(fromRoute)) slideInHorizontally(tween(400, easing = FluidEasing)) { -it / 7 } + fadeIn(tween(340, easing = FluidEasing))
    else fadeIn(tween(380, easing = FluidEasing))

private fun pushPopExit(): ExitTransition =
    slideOutHorizontally(tween(400, easing = FluidEasing)) { it / 2 } + fadeOut(tween(300, 50, FluidEasing))

/**
 * Fixed-width pill. The selected slot grows to fit its label (weights animate), and a single highlight slides
 * between slots on its own spring, so the bar never changes size or shifts sideways.
 */
@Composable
private fun BottomBar(current: String, onSelect: (String) -> Unit) {
    val sel = tabIndex(current).coerceAtLeast(0)
    val view = LocalView.current
    val layout = rememberScreenLayout()
    val weights = tabs.indices.map { i ->
        animateFloatAsState(if (i == sel) 2.1f else 1f, spring(dampingRatio = 0.82f, stiffness = 420f), label = "w$i").value
    }
    val pos by animateFloatAsState(sel.toFloat(), spring(dampingRatio = 0.78f, stiffness = 380f), label = "pos")
    BoxWithConstraints(
        Modifier.navigationBarsPadding()
            .padding(start = layout.horizontalPadding, end = layout.horizontalPadding, bottom = 14.dp)
            .widthIn(max = 460.dp).fillMaxWidth().height(62.dp)
            .shadow(28.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(CircleShape).background(Color(0xF2151520)).border(1.dp, Color(0x14FFFFFF), CircleShape)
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
                val tint by animateColorAsState(if (selected) Nf.Violet else Nf.TextMute, tween(220), label = "tint")
                val iconScale by animateFloatAsState(if (selected) 1f else 0.92f, spring(dampingRatio = 0.5f, stiffness = 500f), label = "is")
                Row(
                    Modifier.weight(weights[i]).fillMaxHeight().clip(CircleShape)
                        .clickable(remember { MutableInteractionSource() }, indication = null) {
                            if (!selected) view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                            onSelect(tab.route)
                        },
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(tab.icon, tab.label, tint = tint, modifier = Modifier.size(22.dp).graphicsLayer { scaleX = iconScale; scaleY = iconScale })
                    AnimatedVisibility(
                        selected,
                        enter = expandHorizontally(spring(dampingRatio = 0.85f, stiffness = 420f)) + fadeIn(tween(200, 80)),
                        exit = shrinkHorizontally(spring(dampingRatio = 0.9f, stiffness = 500f)) + fadeOut(tween(90)),
                    ) {
                        Row {
                            Spacer(Modifier.width(8.dp))
                            Text(tab.label, style = Type.Label, color = Nf.Text, maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
        }
    }
}
