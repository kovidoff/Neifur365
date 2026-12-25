package app.neifur

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.core.app.NotificationManagerCompat
import app.neifur.core.AppUpdater
import app.neifur.core.buildHttpClient
import app.neifur.core.runCatchingCancellable
import app.neifur.player.PlayerActivity
import app.neifur.data.LabsSettings
import app.neifur.data.OfflineCache
import app.neifur.data.Prefs
import app.neifur.data.SavedAnime
import app.neifur.data.WatchEntry
import app.neifur.data.aniskip.AniSkipApi
import app.neifur.data.a365.Account
import app.neifur.data.a365.AccountState
import app.neifur.data.a365.ApiHttpError
import app.neifur.data.a365.Lists
import app.neifur.data.a365.ChannelPilot
import app.neifur.data.a365.Anime365
import app.neifur.data.a365.Episode
import app.neifur.data.a365.Series
import app.neifur.downloads.DownloadManager
import app.neifur.h365.H365Vault
import app.neifur.data.shikimori.ShikimoriApi
import app.neifur.ui.AppearanceSettings
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The little a screen needs to draw a title before its full data arrives. */
data class AnimeStub(
    val id: String, val title: String, val poster: String?, val kind: String? = null,
    val year: Int? = null, val score: Double? = null, val malId: Long = 0L,
) {
    fun saved() = SavedAnime(id, title, poster, kind, year, score, System.currentTimeMillis())
}

fun Series.stub() = AnimeStub(
    if (id <= 0L && myAnimeListId > 0L) "mal:$myAnimeListId" else id.toString(),
    title, posterUrl ?: posterUrlSmall, type, year.takeIf { it > 0 }, score, myAnimeListId,
)

/**
 * What the player was asked to play: the title's episodes, where to start, and which translation
 * ([pick], a studio key) the viewer chose. Each episode resolves its own translation of that studio.
 */
data class PlaySession(
    val anime: AnimeStub, val episodes: List<Episode>, val index: Int, val pick: String?, val pickName: String?,
    val ownerId: Long?, val ownerGen: Long, val isPrivate: Boolean = false,
) {
    fun matches(id: Long?, generation: Long) = ownerId == id && ownerGen == generation

    fun belongsTo(account: Account) =
        account.state.value != AccountState.Unknown && matches(account.profile?.id, account.generation)
}

class Container(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val http = buildHttpClient()
    val prefs = Prefs(app)
    val offlineCache = OfflineCache(app)
    val aniSkip = AniSkipApi(http)
    val shikimori = ShikimoriApi(http, offlineCache)
    val a365 = Anime365(app, http, prefs)
    val account = Account(a365, prefs, scope) { p ->
        // Another account than last time: its own history, picks and marks come in, the previous one's are put
        // aside, and nothing shown so far (new-episode notifications, a half-restored player) is about it.
        if (prefs.claimFor(p.id)) {
            NotificationManagerCompat.from(app).cancelAll()
            app.cacheDir.resolve(PlayerActivity.SESSION_FILE).delete()
        }
    }
    val lists = Lists(a365, account, scope, offlineCache)

    private val connectivityManager: ConnectivityManager? by lazy {
        app.getSystemService(ConnectivityManager::class.java)
    }

    private fun readNetworkKey(): String = runCatching {
        val cm = connectivityManager ?: return@runCatching ""
        val net = cm.activeNetwork ?: return@runCatching ""
        val caps = cm.getNetworkCapabilities(net) ?: return@runCatching net.toString()
        val wifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val cell = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val vpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        "$net|wifi=$wifi|cell=$cell|vpn=$vpn"
    }.getOrDefault("")

    private val initialNetworkKey: String = readNetworkKey()

    /**
     * Fingerprint of the active network (e.g. Wi-Fi vs LTE vs VPN or network handoff). Empty when offline.
     * Re-evaluates the best Anime 365 mirror and video channel automatically whenever the user moves to another network.
     */
    val networkKey: StateFlow<String> = callbackFlow {
        val cm = connectivityManager
        if (cm == null) {
            trySend("")
            awaitClose { }
            return@callbackFlow
        }
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { trySend(readNetworkKey()) }
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) { trySend(readNetworkKey()) }
            override fun onLost(network: Network) { trySend(readNetworkKey()) }
        }
        trySend(readNetworkKey())
        runCatching { cm.registerDefaultNetworkCallback(cb) }
        awaitClose { runCatching { cm.unregisterNetworkCallback(cb) } }
    }.stateIn(scope, SharingStarted.Eagerly, initialNetworkKey)

    /** Whether the phone has a network right now. Coming back online, what failed for lack of it is retried. */
    val online: StateFlow<Boolean> = networkKey
        .map { it.isNotEmpty() }
        .stateIn(scope, SharingStarted.Eagerly, initialNetworkKey.isNotEmpty())

    /** Shared hot DataStore streams so screens render cached values on Frame 0 without cold-Flow pops. */
    val onboardedState: StateFlow<Boolean?> = prefs.onboarded
        .map<Boolean, Boolean?> { it }
        .stateIn(scope, SharingStarted.Eagerly, null)
    val historyState: StateFlow<List<WatchEntry>> = prefs.history
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val picksState: StateFlow<Map<String, String>> = prefs.picks
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())
    val favoritesState: StateFlow<List<SavedAnime>> = prefs.favorites
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val recentSearchesState: StateFlow<List<String>> = prefs.recentSearches
        .stateIn(scope, SharingStarted.Eagerly, emptyList())
    val alertsState: StateFlow<Boolean> = prefs.alerts
        .stateIn(scope, SharingStarted.Eagerly, false)
    val alertsAskedState: StateFlow<Boolean> = prefs.alertsAsked
        .stateIn(scope, SharingStarted.Eagerly, true)
    val preferredKindState: StateFlow<String> = prefs.preferredKind
        .stateIn(scope, SharingStarted.Eagerly, "VoiceRu")
    val appearanceState: StateFlow<AppearanceSettings> = prefs.appearance
        .stateIn(scope, SharingStarted.Eagerly, AppearanceSettings())
    val labsState: StateFlow<LabsSettings> = prefs.labs
        .stateIn(scope, SharingStarted.Eagerly, LabsSettings())
    val winterEnabledState: StateFlow<Boolean> = prefs.winterEnabled
        .stateIn(scope, SharingStarted.Eagerly, true)
    val wrappedDismissedState: StateFlow<Boolean> = prefs.wrappedDismissed
        .stateIn(scope, SharingStarted.Eagerly, false)
    val newYearSeenYearState: StateFlow<Int?> = prefs.newYearSeenYear
        .map<Int, Int?> { it }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val downloads = DownloadManager(app, a365, prefs, http, scope, networkKey)
    val channels = ChannelPilot(a365, prefs, account, scope) {
        app.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false
    }
    val updater = AppUpdater(http, prefs, scope)
    val updateState = updater.state
    val dismissedUpdateVersionState: StateFlow<String?> = prefs.dismissedUpdateVersion
        .stateIn(scope, SharingStarted.Eagerly, null)
    val h365 = H365Vault(
        app = app,
        http = http,
        scope = scope,
        mainTokenProvider = { a365.currentAccessToken() },
        mainAccount = account.state,
        online = online,
    )

    private val outboxLock = Mutex()

    init {
        scope.launch {
            delay(2500)
            updater.checkInBackgroundIfDue()
        }
        // Started offline (or behind blocked Wi-Fi): confirm the account once any working network / VPN appears.
        scope.launch {
            networkKey.collect { key ->
                if (key.isNotEmpty() && account.unconfirmed) {
                    val before = account.state.value
                    account.refresh().join()
                    // Same account as guessed: the state didn't change, so the lists need asking for themselves.
                    if (!account.unconfirmed && account.state.value == before) lists.refresh()
                }
            }
        }
        // Offline watched outbox: sync episode marks made while offline once the network & account are ready.
        scope.launch {
            combine(online, account.state, account.awaitingConfirmation, prefs.pendingWatched.map { it.isNotEmpty() }) { on, acc, pending, has ->
                (acc as? AccountState.SignedIn)?.profile?.id?.takeIf { on && !pending && has }
            }.distinctUntilChanged().collectLatest { readyOwner ->
                if (readyOwner == null) return@collectLatest
                delay(1200)
                var backoffMs = 10_000L
                while (currentCoroutineContext().isActive && online.value) {
                    var anyTransientFailure = false
                    var ownerChanged = false
                    outboxLock.withLock {
                        val owner = (account.state.value as? AccountState.SignedIn)?.profile?.takeIf { it.id == readyOwner && !account.unconfirmed } ?: run {
                            ownerChanged = true
                            return@withLock
                        }
                        val startGen = account.generation
                        val snapshot = prefs.pendingWatched.first()
                        if (snapshot.isEmpty()) return@withLock
                        val appliedEntries = ArrayList<app.neifur.data.a365.ListEntry>()
                        val touchedAnime = LinkedHashSet<Long>()
                        var progressed = false
                        for (item in snapshot) {
                            if (account.profile?.id != owner.id || account.generation != startGen) {
                                ownerChanged = true
                                break
                            }
                            val res = runCatching { a365.markWatched(item.translationId) }
                            res.onSuccess { entry ->
                                if (account.profile?.id != owner.id || account.generation != startGen) {
                                    ownerChanged = true
                                } else {
                                    prefs.removePendingWatched(item.translationId, expectedOwnerId = owner.id)
                                    progressed = true
                                    if (entry != null) appliedEntries += entry
                                    else if (item.animeId > 0L) touchedAnime += item.animeId
                                }
                            }.onFailure { err ->
                                if (err is CancellationException) throw err
                                if (err is ApiHttpError && (err.code == 422 || err.code == 404)) {
                                    prefs.removePendingWatched(item.translationId, expectedOwnerId = owner.id)
                                    progressed = true
                                } else {
                                    anyTransientFailure = true
                                    if (!online.value) return@withLock
                                }
                            }
                            if (ownerChanged) break
                        }
                        if (!ownerChanged && account.profile?.id == owner.id && account.generation == startGen) {
                            if (appliedEntries.isNotEmpty()) {
                                lists.applyEntries(appliedEntries, expectedOwnerId = owner.id, expectedGen = startGen)
                            }
                            touchedAnime.forEach {
                                lists.reload(it, expectedOwnerId = owner.id, expectedGen = startGen)
                            }
                        }
                        if (progressed && !anyTransientFailure) backoffMs = 10_000L
                    }
                    if (ownerChanged || !online.value) break
                    val remaining = prefs.pendingWatched.first()
                    if (remaining.isEmpty()) break
                    if (anyTransientFailure) {
                        delay(backoffMs)
                        backoffMs = (backoffMs * 2L).coerceAtMost(60_000L)
                    }
                }
            }
        }
        // Switched Wi-Fi / LTE / VPN: re-verify the active mirror and video channel in background.
        scope.launch {
            var lastKey = networkKey.value
            networkKey.drop(1).collectLatest { key ->
                if (key.isEmpty() || key == lastKey) return@collectLatest
                lastKey = key
                delay(1500)
                a365.clearFailoverHost()
                launch { runCatchingCancellable { a365.ensureMirrorWorking() } }
                channels.onNetworkChanged()
            }
        }
    }

    val stubs: MutableMap<String, AnimeStub> = java.util.Collections.synchronizedMap(
        object : LinkedHashMap<String, AnimeStub>(200, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, AnimeStub>?): Boolean = size > 200
        }
    )
    fun getStub(id: String): AnimeStub? = stubs[id]
    fun remember(stub: AnimeStub) { stubs[stub.id] = stub }

    @Volatile var session: PlaySession? = null

    fun playback(anime: AnimeStub, episodes: List<Episode>, index: Int, pick: String?, pickName: String?) =
        PlaySession(anime, episodes, index, pick, pickName, account.profile?.id, account.generation)

    fun playbackPrivate(anime: AnimeStub, episodes: List<Episode>, index: Int, pick: String?, pickName: String?) =
        PlaySession(anime, episodes, index, pick, pickName, (h365.account.value as? AccountState.SignedIn)?.profile?.id, h365.generation, isPrivate = true)

    /** The player just closed: the main screen re-seats the system bars once it is back in portrait. */
    @Volatile var reseatBars = false

    /** A title to open once the app is on screen (tapped in a new-episode notification). */
    val pendingOpen = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** Opens the Downloads screen once the app is on screen (tapped on the download notification). */
    val pendingDownloads = kotlinx.coroutines.flow.MutableStateFlow(false)
}

class NeifurApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: Container
        private set

    override fun onCreate() {
        super.onCreate()
        app.neifur.core.DebugLog.install(this)
        container = Container(this)
        // Keeps the hourly new-episode check alive across updates and reboots (WorkManager restores it itself).
        container.scope.launch { if (container.prefs.alerts.first()) app.neifur.alerts.EpisodeAlerts.schedule(this@NeifurApp, true) }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.http })) }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
            .diskCache { DiskCache.Builder().directory(cacheDir.resolve("posters")).maxSizeBytes(256L shl 20).build() }
            .crossfade(180)
            .build()
}

val Context.container: Container get() = (applicationContext as NeifurApp).container

@Composable
inline fun <reified T : ViewModel> nfViewModel(
    key: String? = null,
    owner: androidx.lifecycle.ViewModelStoreOwner? = null,
    crossinline create: (Container) -> T,
): T {
    val c = LocalContext.current.container
    val store = owner ?: checkNotNull(androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner.current)
    return viewModel(viewModelStoreOwner = store, key = key, factory = viewModelFactory { initializer { create(c) } })
}
