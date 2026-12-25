package app.neifur.player

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color as AColor
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.util.Rational
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.neifur.AnimeStub
import app.neifur.PlaySession
import app.neifur.data.a365.AccountState
import app.neifur.data.a365.Episode
import kotlinx.serialization.json.jsonObject
import app.neifur.container
import app.neifur.core.ApiError
import app.neifur.core.userMessage
import app.neifur.data.a365.ApiHttpError
import app.neifur.data.a365.EmbedStream
import app.neifur.data.a365.Picker
import app.neifur.data.a365.Translation
import app.neifur.data.a365.TranslationKind
import app.neifur.data.a365.VideoChannel
import app.neifur.data.aniskip.skipSegmentsToChapters
import app.neifur.data.WatchEntry
import app.neifur.data.findForEpisode
import app.neifur.ui.NeifurTheme
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun canAutoEnterPip(loaded: Boolean, paused: Boolean, ended: Boolean, isPrivate: Boolean = false): Boolean =
    !isPrivate && loaded && !paused && !ended

internal fun shouldFinishOnStop(inPip: Boolean, isScreenInteractive: Boolean): Boolean =
    inPip && isScreenInteractive

internal fun resolveResumePosition(
    loaded: Boolean,
    currentPos: Double,
    pendingPos: Double?,
    streamStart: Double,
): Double = when {
    // END_FILE clears loaded before calling recover(), but retains the last time-pos.
    currentPos.isFinite() && (currentPos > 0.0 || (loaded && currentPos == 0.0)) -> currentPos
    pendingPos != null && pendingPos.isFinite() && pendingPos >= 0.0 -> pendingPos
    streamStart.isFinite() && streamStart > 0.0 -> streamStart
    else -> 0.0
}

internal fun resolvePreservePaused(
    loaded: Boolean,
    playerPaused: Boolean,
    streamPaused: Boolean,
): Boolean = if (loaded) playerPaused else streamPaused

internal fun buildWatchedEpisodeIds(
    animeId: String,
    episodes: List<Episode>,
    history: List<WatchEntry>,
    watchedOnSite: Int,
): Set<Long> {
    val numberCounts = episodes.groupingBy { it.number }.eachCount()
    val own = history.filter { it.animeId == animeId }
    val byEpId = HashMap<Long, WatchEntry>(own.size)
    val byLegacyNum = HashMap<Int, WatchEntry>(own.size)
    for (entry in own) {
        if (entry.episodeId != null) {
            if (entry.episodeId !in byEpId) byEpId[entry.episodeId] = entry
        } else if (entry.episode > 0 && entry.episode !in byLegacyNum) {
            byLegacyNum[entry.episode] = entry
        }
    }
    val done = HashSet<Long>()
    for (e in episodes) {
        val ambiguous = (numberCounts[e.number] ?: 0) > 1
        val local = byEpId[e.id] ?: if (!ambiguous) byLegacyNum[e.number] else null
        val isWhole = e.episodeInt != null && e.episodeInt > 0.0 && e.episodeInt % 1.0 == 0.0
        if (local?.finished == true || (watchedOnSite > 0 && isWhole && !ambiguous && e.number in 1..watchedOnSite)) {
            done += e.id
        }
    }
    return done
}

class PlayerActivity : ComponentActivity() {
    private lateinit var player: MpvPlayer
    private var sessionState by mutableStateOf<PlaySession?>(null)
    private val session: PlaySession get() = sessionState!!
    private var index by mutableIntStateOf(0)
    private var resolving by mutableStateOf(true)
    private var reconnecting by mutableStateOf(false)
    private var error by mutableStateOf<String?>(null)
    private var inPip by mutableStateOf(false)
    private var backgrounded by mutableStateOf(false)
    private var pendingResumeReload = false
    private var resumeReloadAt: Double? = null
    private var resumeReloadPaused = false
    private var loadJob: Job? = null
    private var recoverJob: Job? = null
    private var pipUpdateJob: Job? = null
    private var reconnects = 0
    /** The translation playing, the alternatives for this episode and the qualities, for the panel and title. */
    private var stream by mutableStateOf(StreamUi())
    private var notice by mutableStateOf<String?>(null)
    /** Episodes of this title finished on this phone or marked on Anime 365, for the checkmarks in the episode list. */
    private var watchedIds by mutableStateOf<Set<Long>>(emptySet())
    /** Cached pref so saveProgress() can synchronously queue watched downloads before onDestroy() flushes them. */
    private var autoDeleteWatchedEnabled = false
    private var autoNextEnabled by mutableStateOf(true)
    /** Restored when returning from PiP so manual player brightness never leaks onto other apps. */
    private var savedWindowBrightness: Float = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
    /** The studio key the viewer wants; each episode resolves it to its own translation. */
    private var pick: String? = null
    /** The picked studio as the site writes it, for messages ("ХЗ Лол", not "хз лол"). */
    private var pickName: String? = null
    /** Translations already marked watched on Anime 365 in this session. */
    private val marked = HashSet<Long>()
    /** Downloaded episodes finished during this session, deleted safely once playback moves on or closes. */
    private val deleteOnClose = HashSet<Long>()
    /** The episode and translation whose file is actually open: progress and "watched" go to these, not to the
     *  episode just tapped, which may still be loading. */
    private var playingIndex = -1
    private var playingTr: Translation? = null
    /** Seconds per skip, from the settings. */
    private var seekStep = 10
    private var sleep by mutableStateOf<SleepTimer>(SleepTimer.Off)
    private var sleepRemainingMs by mutableLongStateOf(0L)
    /** Set when an "end of episode" sleep timer fires so auto-advance stays suppressed on that episode. */
    private var sleepStoppedEpisode by mutableStateOf(false)
    private var aniSkipEnabled by mutableStateOf(false)
    private var aniSkipJob: Job? = null
    private var resolvedMalId: Long = 0L
    private var prefetchJob: Job? = null
    @Volatile private var prefetched: PrefetchedEpisode? = null
    private lateinit var media: MediaControls

    private data class PrefetchedEpisode(
        val embed: app.neifur.data.a365.Embed,
        val episodeId: Long,
        val pick: String?,
        val quality: Int,
        val options: Map<TranslationKind, List<Translation>>,
        val chosen: Translation,
        val streams: List<EmbedStream>,
        val subPath: String?,
        val fetchedAtMs: Long,
    )

    private val noisyReceiver = object : BroadcastReceiver() {
        // Headphones pulled out or Bluetooth gone: pause instead of playing out loud.
        override fun onReceive(c: Context, i: Intent) { if (::player.isInitialized) player.pause(true) }
    }

    /** Where the picture is on screen: PiP animates from exactly this rectangle instead of the whole window. */
    private var videoRect: android.graphics.Rect? = null

    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.getStringExtra("cmd")) {
                "toggle" -> player.toggle()
                "back" -> player.seekBy(-seekStep.toDouble())
                "fwd" -> player.seekBy(seekStep.toDouble())
            }
        }
    }

    private fun hideSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun syncContainerSession() {
        val cur = sessionState ?: return
        val updated = cur.copy(index = index, pick = pick, pickName = pickName)
        sessionState = updated
        container.session = updated
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(SystemBarStyle.dark(AColor.TRANSPARENT), SystemBarStyle.dark(AColor.TRANSPARENT))
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        }
        // Keep the live generation on recreation. Disk state is only used after process death.
        val s = container.session ?: savedInstanceState?.let { restoreSession() }?.also { container.session = it }
        if (s == null || (!s.isPrivate && container.account.state.value != AccountState.Unknown && !s.belongsTo(container.account))) {
            if (container.session === s) container.session = null
            finish()
            return
        }
        sessionState = s
        lifecycleScope.launch {
            container.account.state.collect { state ->
                if (state == AccountState.Unknown) return@collect
                val active = sessionState ?: return@collect
                if (active.isPrivate) return@collect
                if (!active.belongsTo(container.account)) {
                    if (container.session === active) container.session = null
                    synchronized(deleteOnClose) { deleteOnClose.clear() }
                    finish()
                }
            }
        }
        lifecycleScope.launch {
            combine(snapshotFlow { sessionState?.isPrivate == true }, container.h365.flagSecure) { priv, secure ->
                priv && secure
            }.collect { applySecure ->
                if (applySecure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
        resolvedMalId = s.anime.malId
        index = s.index
        pick = s.pick
        pickName = s.pickName
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()
        player = MpvPlayer(this)
        player.onFileLoaded = { reconnecting = false; lifecycleScope.launch { applyTrackPrefs() } }
        player.onOpenFailed = ::handleOpenFailed
        player.onStreamError = {
            // This callback only runs for a previously opened file, including a seek back to zero.
            streamPaused = player.paused
            resumeReloadAt = player.position.takeIf { it.isFinite() && it >= 0.0 }
            recover()
        }
        lifecycleScope.launch {
            container.networkKey.drop(1).collect { key ->
                if (key.isNotEmpty()) { channelChecked = false; clearPrefetch() }
            }
        }
        lifecycleScope.launch { player.changeSubScale(container.prefs.subScale()) }
        lifecycleScope.launch { container.prefs.normalizeAudio.collect { player.setAudioNormalize(it) } }
        lifecycleScope.launch {
            container.prefs.aniSkip.collect { on ->
                aniSkipEnabled = on
                if (!on) { aniSkipJob?.cancel(); player.setExternalChapters(emptyList()) }
            }
        }
        // Fetch verified AniSkip OP/ED markers once the video's true duration is known (strictly guarded against studio intros).
        lifecycleScope.launch {
            snapshotFlow { Triple(aniSkipEnabled, player.loaded, playingIndex) to player.duration }.collectLatest { (triple, dur) ->
                if (sessionState?.isPrivate == true) return@collectLatest
                val (enabled, loaded, epIdx) = triple
                aniSkipJob?.cancel()
                if (!enabled || !loaded || dur <= 60.0 || epIdx < 0) return@collectLatest
                val ep = session.episodes.getOrNull(epIdx) ?: return@collectLatest
                if (ep.number <= 0) return@collectLatest
                if (ep.episodeInt != null && ep.episodeInt != ep.number.toDouble()) return@collectLatest
                aniSkipJob = launch {
                    val mal = resolvedMalId.takeIf { it > 0L } ?: run {
                        val sid = session.anime.id.toLongOrNull() ?: return@run 0L
                        runCatching { container.a365.series(sid).myAnimeListId }.getOrDefault(0L)
                            .also { if (it > 0L) resolvedMalId = it }
                    }
                    if (mal <= 0L) return@launch
                    val segs = container.aniSkip.skipTimes(mal, ep.number, dur)
                    if (playingIndex == epIdx && player.loaded && aniSkipEnabled) {
                        player.setExternalChapters(skipSegmentsToChapters(segs, dur))
                    }
                }
            }
        }
        lifecycleScope.launch {
            container.prefs.savedBrightness()?.let { b ->
                savedWindowBrightness = b
                if (!inPip) window.attributes = window.attributes.apply { screenBrightness = b }
            }
        }
        lifecycleScope.launch { container.prefs.autoDeleteWatched.collect { autoDeleteWatchedEnabled = it } }
        lifecycleScope.launch { container.prefs.autoNext.collect { autoNextEnabled = it } }
        media = MediaControls(
            this, player,
            onNext = { if (index + 1 < session.episodes.size) loadEpisode(index + 1) },
            onPrevious = { if (index > 0) loadEpisode(index - 1) },
            step = { seekStep },
        )
        loadEpisode(index)

        ContextCompat.registerReceiver(this, pipReceiver, IntentFilter(PIP_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
        ContextCompat.registerReceiver(this, noisyReceiver, IntentFilter(android.media.AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
        lifecycleScope.launch { container.prefs.seekStep.collect { seekStep = it; schedulePipUpdate() } }
        // Starting to play keeps the screen awake and takes audio focus; pausing or ending lets the phone sleep.
        lifecycleScope.launch {
            snapshotFlow { player.loaded && !player.paused && !player.ended }.collect { playing ->
                if (playing) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    media.takeFocus()
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
        }
        // Sleep timer countdown: ticks once a second only while a timed sleep timer is armed.
        lifecycleScope.launch {
            snapshotFlow { sleep }.collectLatest { t ->
                when (t) {
                    SleepTimer.Off, SleepTimer.EndOfEpisode -> sleepRemainingMs = 0L
                    is SleepTimer.Until -> {
                        while (isActive) {
                            val left = t.endAtMs - android.os.SystemClock.elapsedRealtime()
                            if (left <= 0L) {
                                sleep = SleepTimer.Off
                                sleepRemainingMs = 0L
                                sleepStoppedEpisode = true
                                saveProgress()
                                player.pause(true)
                                notice = "Таймер сна сработал — пауза"
                                break
                            }
                            sleepRemainingMs = left
                            delay(1000)
                        }
                    }
                }
            }
        }
        // Sleep timer "at end of episode": pauses and suppresses auto-next once playback finishes.
        lifecycleScope.launch {
            snapshotFlow { player.ended }.collect { ended ->
                if (!ended) sleepStoppedEpisode = false
                else {
                    if (player.loaded) { saveProgress(); markIfWatched() }
                    if (sleep == SleepTimer.EndOfEpisode) {
                        sleepStoppedEpisode = true
                        sleep = SleepTimer.Off
                        player.pause(true)
                        notice = "Таймер сна: серия закончилась"
                    }
                }
            }
        }
        lifecycleScope.launch {
            snapshotFlow { listOf(player.paused, player.loaded, player.ended, player.speed, index, player.duration.toInt(), stream.current?.id, sessionState?.anime?.id) }.collect { syncMedia() }
        }
        lifecycleScope.launch {
            snapshotFlow { player.paused }.drop(1).collect { paused ->
                if (player.loaded) {
                    streamPaused = paused
                    if (paused) saveProgress()
                }
            }
        }

        // Progress is persisted every 20 s during playback (plus immediately on pause, EOF, stop, and episode switch).
        lifecycleScope.launch {
            var tick = 0
            while (isActive) {
                delay(5000)
                syncMedia()
                if (!player.paused) {
                    markIfWatched()
                    maybePrefetchNext()
                    if (++tick >= 4) { tick = 0; saveProgress() }
                }
            }
        }
        // Stall watchdog: Anime 365's video servers sometimes drop the extra connection a seek opens, and the
        // picture freezes for good. After 8 s stuck, reopen the episode at the same spot with fresh links.
        lifecycleScope.launch {
            var stuck = 0
            var last = -1.0
            while (isActive) {
                delay(1000)
                val moving = player.position != last
                last = player.position
                when {
                    !player.loaded || player.paused || player.ended || stream.offline || reconnecting || resolving -> stuck = 0
                    player.buffering && !moving -> if (++stuck >= 8) { stuck = 0; recover() }
                    else -> { stuck = 0; if (moving) reconnects = 0 }
                }
            }
        }
        lifecycleScope.launch { snapshotFlow { notice }.collectLatest { if (it != null) { delay(4500); notice = null } } }
        lifecycleScope.launch {
            snapshotFlow { Triple(sessionState?.anime?.id, sessionState?.episodes, sessionState?.isPrivate == true) }.collectLatest { (animeId, eps, isPriv) ->
                if (animeId == null || eps == null) { watchedIds = emptySet(); return@collectLatest }
                val seriesId = animeId.toLongOrNull()
                if (isPriv) {
                    val ownHistory = container.h365.history.map { list -> list.filter { it.animeId == animeId } }.distinctUntilChanged()
                    val ownWatched = container.h365.lists.map { lists -> if (seriesId != null) lists[seriesId]?.watched ?: 0 else 0 }.distinctUntilChanged()
                    combine(ownHistory, ownWatched) { h, w -> buildWatchedEpisodeIds(animeId, eps, h, w) }
                        .collect { watchedIds = it }
                } else {
                    val ownHistory = container.prefs.history.map { list -> list.filter { it.animeId == animeId } }.distinctUntilChanged()
                    val ownWatched = container.lists.state.map { lists -> if (seriesId != null) lists.titles[seriesId]?.entry?.watched ?: 0 else 0 }.distinctUntilChanged()
                    combine(ownHistory, ownWatched) { h, w -> buildWatchedEpisodeIds(animeId, eps, h, w) }
                        .collect { watchedIds = it }
                }
            }
        }
        // Keep the PiP window's buttons (and auto-enter) in step with playback.
        lifecycleScope.launch {
            snapshotFlow { listOf(player.paused, player.loaded, player.ended, player.videoW, player.videoH) }.collect { schedulePipUpdate() }
        }

        setContent {
            val appearance by container.appearanceState.collectAsStateWithLifecycle()
            NeifurTheme(appearance) {
                val curSession = sessionState ?: return@NeifurTheme
                PlayerScreen(
                    player = player, session = curSession, index = index, resolving = resolving, reconnecting = reconnecting,
                    error = error, inPip = inPip, isForeground = !backgrounded || inPip, stream = stream, notice = notice, watchedIds = watchedIds,
                    sleep = sleep, sleepRemainingMs = { sleepRemainingMs },
                    autoNextBlocked = !autoNextEnabled || sleep == SleepTimer.EndOfEpisode || sleepStoppedEpisode,
                    allowPip = !curSession.isPrivate,
                    onTranslation = ::switchTranslation, onHeight = { h -> loadEpisode(index, resumeAt = player.position, height = h, keep = true, preservePaused = player.paused) },
                    onBack = { finish() }, onRetry = { channelChecked = false; channelProbeJob?.cancel(); channelProbeJob = null; freshEmbedRetried = false; clearPrefetch(); loadEpisode(index) }, onEpisode = { loadEpisode(it) }, onPip = { enterPip() },
                    onVideoBounds = { r ->
                        val rect = android.graphics.Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
                        if (!inPip && rect.width() > 0 && rect != videoRect) { videoRect = rect; schedulePipUpdate() }
                    },
                    onSelectTrack = ::selectTrack, onSubScale = { v ->
                        player.changeSubScale(v); lifecycleScope.launch { container.prefs.setSubScale(v) }
                    },
                    onSleepMinutes = { mins ->
                        sleep = SleepTimer.Until(android.os.SystemClock.elapsedRealtime() + mins * 60_000L)
                        notice = "Таймер сна: $mins мин"
                    },
                    onSleepExtend = { mins ->
                        (sleep as? SleepTimer.Until)?.let { cur ->
                            val base = maxOf(cur.endAtMs, android.os.SystemClock.elapsedRealtime())
                            sleep = SleepTimer.Until(base + mins * 60_000L)
                        }
                    },
                    onSleepEnd = { sleep = SleepTimer.EndOfEpisode; notice = "Таймер сна: в конце серии" },
                    onSleepOff = { sleep = SleepTimer.Off },
                )
            }
        }
    }

    /** singleTask: launching another anime or episode while PlayerActivity is alive (e.g. in PiP) must switch to it. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val next = container.session ?: return
        val cur = sessionState
        val sameEpId = cur?.episodes?.getOrNull(index)?.id == next.episodes.getOrNull(next.index)?.id
        if (cur != null && cur.isPrivate == next.isPrivate && cur.matches(next.ownerId, next.ownerGen) &&
            cur.anime.id == next.anime.id && index == next.index && sameEpId && pick == next.pick &&
            cur.episodes.map { it.id } == next.episodes.map { it.id }
        ) return
        if (::player.isInitialized && player.loaded) saveProgress()
        // Stop old playback and clear active ownership BEFORE swapping sessionState so PL-01 cross-writes never happen.
        if (::player.isInitialized) player.stop()
        playingIndex = -1
        playingTr = null
        openJob?.cancel()
        openFallbackJob?.cancel()
        loadJob?.cancel()
        flushWatchedDeletes()
        marked.clear()
        clearPrefetch()
        aniSkipJob?.cancel()
        sessionState = next
        resolvedMalId = next.anime.malId
        index = next.index
        pick = next.pick
        pickName = next.pickName
        stream = StreamUi()
        error = null
        notice = null
        sleepStoppedEpisode = false
        backgrounded = false
        channelChecked = false
        channelProbeJob?.cancel()
        channelProbeJob = null
        freshEmbedRetried = false
        streamUrls = emptyList()
        streamUrlIndex = 0
        openFallbackJob?.cancel()
        loadEpisode(next.index)
    }

    /**
     * Opens episode [i]: finds the viewer's studio among its translations (or the closest one), asks Anime 365
     * for the video links, fetches subtitles when it's a subtitle translation, and starts at the saved spot.
     * [keep] reuses the current translation (quality change, reconnect) instead of picking again.
     */
    private var streamPaused = false

    private suspend fun fetchSubtitlesWithFallback(embed: app.neifur.data.a365.Embed, trId: Long, priv: Boolean): String? {
        val candidates = buildList {
            embed.subtitlesUrl?.takeIf { it.isNotBlank() }?.let { add(it to "ass") }
            embed.subtitlesVttUrl?.takeIf { it.isNotBlank() }?.let { add(it to "vtt") }
        }
        for ((url, ext) in candidates) {
            val path = app.neifur.core.runCatchingCancellable {
                val text = if (priv) container.h365.api.subtitles(url) else container.a365.subtitles(url)
                if (text.isBlank()) return@runCatchingCancellable null
                writeSubAtomically(trId, ext, text, priv)
            }.getOrNull()
            if (path != null) return path
        }
        return null
    }

    private suspend fun writeSubAtomically(trId: Long, ext: String, text: String, priv: Boolean): String = withContext(Dispatchers.IO) {
        val dirName = if (priv) "h365_subs" else "subs"
        val subsDir = java.io.File(cacheDir, dirName).apply { mkdirs() }
        val target = subsDir.resolve("$trId.$ext")
        val tmp = subsDir.resolve("$trId.$ext.${System.nanoTime()}.tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(target)) {
            target.writeText(text)
            tmp.delete()
        }
        target.absolutePath
    }

    private fun loadEpisode(
        i: Int,
        resumeAt: Double? = null,
        height: Int? = null,
        keep: Boolean = false,
        fromRecover: Boolean = false,
        preservePaused: Boolean = false,
        rollback: Triple<StreamUi, String?, String?>? = null,
        persistPick: String? = null,
    ) {
        val ep = session.episodes.getOrNull(i) ?: return
        if (resumeAt == null && player.loaded) saveProgress()
        // Always cancel stale background jobs so an old channel-check or reconnect never overrides a manual switch.
        openJob?.cancel()
        openFallbackJob?.cancel()
        if (!fromRecover) {
            channelProbeJob?.cancel()
            channelProbeJob = null
            recoverJob?.cancel()
            reconnects = 0
            reconnecting = false
            freshEmbedRetried = false
        } else {
            clearPrefetch()
        }
        // Another episode (or a fresh start): close the old file now. Left playing while the new links load, it
        // would be saved and marked on the site under the new episode's number.
        if (resumeAt == null) {
            pendingResumeReload = false
            resumeReloadAt = null
            resumeReloadPaused = false
            aniSkipJob?.cancel()
            sleepStoppedEpisode = false; player.stop(); playingIndex = -1; playingTr = null
            flushWatchedDeletes(keepEpisodeId = ep.id)
        }
        index = i; resolving = resumeAt == null; error = null
        syncContainerSession()
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            runCatching {
                val c = container
                val priv = session.isPrivate
                // Prefer a locally downloaded copy on normal playback (and when recovering an offline episode).
                val local = if (!priv && height == null && (!keep || stream.offline)) c.downloads.localFile(ep.id) else null
                if (local != null) {
                    val tr = local.meta.toTranslation()
                    val sub = local.sub?.let { Triple(it.absolutePath, local.meta.studioName, local.meta.subLang) }
                    stream = StreamUi(
                        options = mapOf(tr.kind to listOf(tr)),
                        current = tr,
                        heights = listOf(local.meta.height),
                        height = local.meta.height,
                        externalSubs = sub != null,
                        offline = true,
                    )
                    val ambiguous = session.episodes.count { it.number == ep.number } > 1
                    val start = resumeAt ?: c.prefs.history.first()
                        .findForEpisode(session.anime.id, ep.id, ep.number, ambiguousNumber = ambiguous)
                        ?.takeIf { !it.finished && it.positionSec > 15 }?.positionSec ?: 0.0
                    streamUrls = emptyList()
                    streamUrlIndex = 0
                    streamSub = sub
                    streamRef = null
                    streamStart = start
                    streamPaused = preservePaused
                    player.preferAudio(if (tr.kind == TranslationKind.VoiceRu) "ru,rus" else if (tr.kind == TranslationKind.VoiceEn) "en,eng" else "ja,jpn,jp")
                    playingIndex = i; playingTr = tr
                    recoverJob?.cancel()
                    player.load(local.video.absolutePath, start, sub, null) { (backgrounded && !inPip) || preservePaused }
                    return@runCatching
                }
                val quality = c.prefs.quality.first()
                val reuse = stream.current?.takeIf { keep && it.episodeId == ep.id }
                val cached = if (resumeAt == null && height == null && !keep && !fromRecover) {
                    prefetched?.takeIf {
                        it.episodeId == ep.id && it.pick == pick && it.quality == quality &&
                            System.currentTimeMillis() - it.fetchedAtMs < 6 * 60_000L
                    }?.also { prefetched = null }
                } else null

                val tr: Translation
                val streams: List<EmbedStream>
                val subs: String?
                if (cached != null) {
                    stream = StreamUi(cached.options, cached.chosen)
                    tr = cached.chosen
                    if (pick != null && tr.pickKey != pick) {
                        val name = pickName ?: pick!!.substringAfter('|').replaceFirstChar { it.uppercase() }
                        notice = "У $name нет этой серии — включён ${tr.author}"
                    }
                    streams = cached.streams
                    subs = cached.subPath?.takeIf { withContext(Dispatchers.IO) { java.io.File(it).exists() } }
                        ?: fetchSubtitlesWithFallback(cached.embed, tr.id, priv)
                } else {
                    tr = reuse ?: run {
                        val list: List<Translation> = if (priv) c.h365.api.episode(ep.id).translations.orEmpty() else c.a365.episode(ep.id).translations.orEmpty()
                        val kind = runCatching {
                            TranslationKind.valueOf(if (priv) c.h365.prefs.preferredKind.first() else c.prefs.preferredKind.first())
                        }.getOrDefault(TranslationKind.VoiceRu)
                        val favs: List<String> = if (priv) c.h365.prefs.favouriteStudios.first().toList() else c.prefs.favouriteAuthors()
                        val chosen = Picker.choose(list, pick, kind, favs, quality)
                            ?: throw ApiError("Для этой серии пока нет ни одного перевода")
                        stream = StreamUi(Picker.options(list, quality), chosen)
                        // The chosen studio skipped this episode: say which one plays instead.
                        if (pick != null && chosen.pickKey != pick) {
                            val name = pickName ?: pick!!.substringAfter('|').replaceFirstChar { it.uppercase() }
                            notice = "У $name нет этой серии — включён ${chosen.author}"
                        }
                        chosen
                    }
                    val embed = if (priv) c.h365.api.embed(tr.id) else c.a365.embed(tr.id)
                    streams = embed.stream.filter { it.urls.isNotEmpty() }.sortedByDescending { it.height }
                    if (streams.isEmpty()) throw ApiError("Видео для этого перевода не найдено")
                    subs = fetchSubtitlesWithFallback(embed, tr.id, priv)
                }
                val want = height ?: quality
                val s = streams.firstOrNull { it.height <= want } ?: streams.last()
                stream = stream.copy(current = tr, heights = streams.map { it.height }.distinct(), height = s.height, externalSubs = subs != null, offline = false)
                val ambiguous = session.episodes.count { it.number == ep.number } > 1
                val hist = if (priv) c.h365.prefs.history.first() else c.prefs.history.first()
                val start = resumeAt ?: hist
                    .findForEpisode(session.anime.id, ep.id, ep.number, ambiguousNumber = ambiguous)
                    ?.takeIf { !it.finished && it.positionSec > 15 }?.positionSec ?: 0.0
                player.preferAudio(if (tr.kind == TranslationKind.VoiceRu) "ru,rus" else if (tr.kind == TranslationKind.VoiceEn) "en,eng" else "ja,jpn,jp")
                val subLang = if (tr.kind == TranslationKind.SubEn) "en" else if (tr.typeLang.isNotBlank()) tr.typeLang else "ru"
                streamUrls = s.urls.distinct()
                streamUrlIndex = 0
                streamSub = subs?.let { Triple(it, tr.author, subLang) }
                streamRef = (if (priv) c.h365.api.baseUrl() else c.a365.baseUrl()) + "/"
                streamStart = start
                streamPaused = preservePaused
                playingIndex = i; playingTr = tr
                recoverJob?.cancel()
                if (priv) {
                    persistPick?.let { c.h365.prefs.setPick(session.anime.id, it) }
                } else {
                    persistPick?.takeIf { session.belongsTo(c.account) }?.let { c.prefs.setPick(session.anime.id, it) }
                }
                player.load(streamUrls.first(), start, streamSub, streamRef) { (backgrounded && !inPip) || streamPaused }
                if (!priv) watchOpening(ep.id, start)
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                if (!session.isPrivate) app.neifur.core.DebugLog.e("Player", "Episode load failed", it)
                reconnecting = false
                if (!fromRecover && resumeAt != null && player.loaded) {
                    // Keep the currently playing stream alive instead of showing a full-screen error over active video.
                    rollback?.let { (oldStream, oldPick, oldName) ->
                        stream = oldStream; pick = oldPick; pickName = oldName; syncContainerSession()
                    }
                    notice = it.userMessage()
                } else if (fromRecover && it !is app.neifur.data.a365.SubscriptionRequired && reconnects < 2 && container.online.value) {
                    notice = it.userMessage()
                    recoverJob?.cancel()
                    recoverJob = lifecycleScope.launch { delay(1500); recover() }
                } else {
                    player.stop()
                    error = it.userMessage()
                }
            }
            resolving = false
        }
    }

    /** Another studio from the panel: same episode, same moment, and it becomes the pick for the next episodes. */
    private fun switchTranslation(t: Translation) {
        val rollback = Triple(stream, pick, pickName)
        clearPrefetch()
        pick = t.pickKey
        pickName = t.author
        syncContainerSession()
        stream = stream.copy(current = t)
        loadEpisode(
            index,
            resumeAt = player.position.takeIf { player.loaded },
            keep = true,
            preservePaused = player.paused,
            rollback = rollback,
            persistPick = t.pickKey,
        )
    }

    /** Past 85% the episode counts as watched on Anime 365 too (the site moves the list counter itself). */
    private fun markIfWatched(snapSession: PlaySession = session) {
        val tr = playingTr ?: return
        if (!player.loaded || player.duration <= 0 || player.position / player.duration < 0.85 || tr.id in marked) return
        if (snapSession.isPrivate) {
            if (!container.h365.api.hasSession()) return
            val owner = snapSession.ownerId ?: return
            val series = snapSession.anime.id.toLongOrNull() ?: return
            marked += tr.id
            container.scope.launch {
                val ok = container.h365.queueWatched(owner, snapSession.ownerGen, series, tr.id)
                if (!ok) marked.remove(tr.id)
            }
            return
        }
        val ownerId = snapSession.ownerId ?: return
        val ownerGen = snapSession.ownerGen
        if (!snapSession.belongsTo(container.account)) return
        val animeId = snapSession.anime.id.toLongOrNull() ?: 0L
        marked += tr.id
        container.scope.launch {
            fun current() = snapSession.belongsTo(container.account)
            if (!current()) return@launch
            if (!container.online.value || container.account.unconfirmed) {
                container.prefs.enqueuePendingWatched(tr.id, animeId, ownerId, ::current)
                return@launch
            }
            runCatching { container.a365.markWatched(tr.id) }
                .onSuccess { entry ->
                    if (entry != null) container.lists.applyEntry(entry, expectedOwnerId = ownerId, expectedGen = ownerGen)
                    else if (animeId > 0L) container.lists.reload(animeId, expectedOwnerId = ownerId, expectedGen = ownerGen)
                }
                .onFailure { e ->
                    if (e !is ApiHttpError || (e.code != 422 && e.code != 404)) {
                        if (current()) container.prefs.enqueuePendingWatched(tr.id, animeId, ownerId, ::current)
                    }
                }
        }
    }

    private fun clearPrefetch() {
        prefetchJob?.cancel()
        prefetchJob = null
        prefetched = null
    }

    /** Quietly resolves the next episode's embed & subtitles once the viewer passes 88% so auto-advance is instant. */
    private fun maybePrefetchNext() {
        if (!autoNextEnabled || sleep == SleepTimer.EndOfEpisode || sleepStoppedEpisode) return
        if (!player.loaded || player.duration <= 60.0 || player.position / player.duration < 0.88) return
        if (playingIndex < 0 || !container.online.value) return
        val nextEp = session.episodes.getOrNull(playingIndex + 1) ?: return
        val priv = session.isPrivate
        if (!priv && container.downloads.localFile(nextEp.id) != null) return
        val targetPick = pick
        val cur = prefetched
        if (cur != null && cur.episodeId == nextEp.id && cur.pick == targetPick &&
            System.currentTimeMillis() - cur.fetchedAtMs < 5 * 60_000L
        ) return
        if (prefetchJob?.isActive == true) return
        prefetchJob = lifecycleScope.launch {
            runCatching {
                val c = container
                val quality = c.prefs.quality.first()
                val list: List<Translation> = if (priv) c.h365.api.episode(nextEp.id).translations.orEmpty() else c.a365.episode(nextEp.id).translations.orEmpty()
                val kind = runCatching {
                    TranslationKind.valueOf(if (priv) c.h365.prefs.preferredKind.first() else c.prefs.preferredKind.first())
                }.getOrDefault(TranslationKind.VoiceRu)
                val favs: List<String> = if (priv) c.h365.prefs.favouriteStudios.first().toList() else c.prefs.favouriteAuthors()
                val chosen = Picker.choose(list, targetPick, kind, favs, quality) ?: return@runCatching
                val embed = if (priv) c.h365.api.embed(chosen.id) else c.a365.embed(chosen.id)
                val streams = embed.stream.filter { it.urls.isNotEmpty() }.sortedByDescending { it.height }
                if (streams.isEmpty()) return@runCatching
                val subPath = fetchSubtitlesWithFallback(embed, chosen.id, priv)
                if (pick == targetPick) {
                    prefetched = PrefetchedEpisode(
                        embed = embed,
                        episodeId = nextEp.id,
                        pick = targetPick,
                        quality = quality,
                        options = Picker.options(list, quality),
                        chosen = chosen,
                        streams = streams,
                        subPath = subPath,
                        fetchedAtMs = System.currentTimeMillis(),
                    )
                }
            }
        }
    }

    private var channelChecked = false
    private var channelProbeJob: Deferred<Pair<VideoChannel?, VideoChannel>?>? = null
    private var openJob: Job? = null
    private var openFallbackJob: Job? = null
    private var streamUrls: List<String> = emptyList()
    private var streamUrlIndex = 0
    private var streamSub: Triple<String, String, String>? = null
    private var streamRef: String? = null
    private var streamStart = 0.0
    private var freshEmbedRetried = false

    private suspend fun probeChannelsOnce(): Pair<VideoChannel?, VideoChannel>? {
        channelProbeJob?.takeIf { it.isActive }?.let { return it.await() }
        if (channelChecked) return null
        val job = lifecycleScope.async { runCatching { container.channels.ensureWorking(preferSwitch = true) }.getOrNull() }
        channelProbeJob = job
        return try {
            job.await().also { channelChecked = true }
        } finally {
            if (channelProbeJob === job) channelProbeJob = null
        }
    }

    /**
     * When libmpv fails to open the current video URL: silently walk backup URLs first, then probe & lock
     * onto the best video channel in the current network, then retry fresh embed links once before showing an error.
     */
    private fun handleOpenFailed() {
        openJob?.cancel()
        openFallbackJob?.cancel()
        if (streamUrlIndex + 1 < streamUrls.size) {
            streamUrlIndex++
            player.load(streamUrls[streamUrlIndex], streamStart, streamSub, streamRef) { (backgrounded && !inPip) || streamPaused }
            sessionState?.episodes?.getOrNull(index)?.id?.let { watchOpening(it, streamStart) }
            return
        }
        if (stream.offline) {
            player.markOpenFailed()
            return
        }
        val targetEpId = sessionState?.episodes?.getOrNull(index)?.id ?: run {
            player.markOpenFailed()
            return
        }
        val at = resolveResumePosition(player.loaded, player.position, resumeReloadAt, streamStart)
        val keepPaused = resolvePreservePaused(player.loaded, player.paused, streamPaused)
        openFallbackJob = lifecycleScope.launch {
            reconnecting = true
            if (sessionState?.isPrivate != true && (!channelChecked || channelProbeJob?.isActive == true)) {
                notice = "Канал не отвечает — подбираем рабочий…"
                val fix = probeChannelsOnce()
                if (sessionState?.episodes?.getOrNull(index)?.id != targetEpId) return@launch
                if (fix != null) {
                    val (old, new) = fix
                    notice = (old?.let { "Канал «${it.label}» не работает, " } ?: "") + "включили «${new.label}»"
                    freshEmbedRetried = true
                    loadEpisode(index, resumeAt = at, height = stream.height.takeIf { it > 0 }, keep = true, preservePaused = keepPaused, fromRecover = true)
                    return@launch
                }
                notice = null
            }
            if (!freshEmbedRetried) {
                freshEmbedRetried = true
                delay(400)
                if (sessionState?.episodes?.getOrNull(index)?.id != targetEpId) return@launch
                loadEpisode(index, resumeAt = at, height = stream.height.takeIf { it > 0 }, keep = true, preservePaused = keepPaused, fromRecover = true)
                return@launch
            }
            reconnecting = false
            player.markOpenFailed()
        }
    }

    /**
     * Video that never starts usually means the account's Anime 365 channel doesn't get through from this network
     * (the site's "без CDN" one is blocked by many Russian providers). Eight seconds without the file opening: test
     * the channels once, switch the account to one that works, and reopen the episode with links from it.
     */
    private fun watchOpening(episodeId: Long, start: Double) {
        if (sessionState?.isPrivate == true) return
        openJob?.cancel()
        if (channelChecked) return
        openJob = lifecycleScope.launch {
            delay(8_000)
            if (player.loaded || player.failed || error != null || channelChecked || (backgrounded && !inPip)) return@launch
            if (session.episodes.getOrNull(index)?.id != episodeId) return@launch
            notice = "Видео не грузится — подбираем рабочий канал…"
            val fix = probeChannelsOnce()
            if (player.loaded || session.episodes.getOrNull(index)?.id != episodeId) return@launch
            if (fix != null) {
                val (old, new) = fix
                notice = (old?.let { "Канал «${it.label}» не работает, " } ?: "") + "включили «${new.label}»"
                val at = resolveResumePosition(player.loaded, player.position, resumeReloadAt, start)
                val keepPaused = resolvePreservePaused(player.loaded, player.paused, streamPaused)
                loadEpisode(index, resumeAt = at, height = stream.height.takeIf { it > 0 }, keep = true, preservePaused = keepPaused, fromRecover = true)
            } else notice = null
        }
    }

    /** The stream broke mid-episode (links expire or the connection dropped): fetch fresh links and continue. */
    private fun recover() {
        if (reconnects >= 3) { player.stop(); error = "Поток оборвался. Проверьте соединение"; reconnecting = false; return }
        reconnects++
        app.neifur.core.DebugLog.w("Player", "Stream error/reconnect #$reconnects")
        reconnecting = true
        val at = resolveResumePosition(player.loaded, player.position, resumeReloadAt, streamStart)
        val keepPaused = resolvePreservePaused(player.loaded, player.paused, streamPaused)
        resumeReloadAt = at
        resumeReloadPaused = keepPaused
        recoverJob?.cancel()
        recoverJob = lifecycleScope.launch {
            delay(600L * reconnects)
            loadEpisode(index, resumeAt = at, height = stream.height.takeIf { it > 0 && !stream.offline }, keep = true, preservePaused = keepPaused, fromRecover = true)
        }
    }

    /** Re-applies the viewer's last explicit language choice to a freshly opened file. */
    private suspend fun applyTrackPrefs() {
        val tracks = player.tracks
        container.prefs.trackPref("audio")?.let { lang ->
            tracks.filter { it.type == "audio" && it.info.lang == lang }
                .maxByOrNull { (if (it.default) 2 else 0) }
                ?.takeIf { !it.selected }?.let { player.select("audio", it.id) }
        }
        when (val pref = container.prefs.trackPref("sub")) {
            null -> {}
            // Never auto-hide subtitles when the viewer explicitly chose a subtitle translation.
            "off" -> if (!stream.isSubs && tracks.any { it.type == "sub" && it.selected }) player.select("sub", null)
            else -> {
                val lang = pref.substringBefore(':')
                val signs = pref.endsWith(":signs")
                tracks.filter { it.type == "sub" && it.info.lang == lang }
                    .maxByOrNull { (if ((it.info.kind == SubKind.Signs) == signs) 4 else 0) + (if (it.default) 1 else 0) }
                    ?.takeIf { !it.selected }?.let { player.select("sub", it.id) }
            }
        }
    }

    private fun selectTrack(type: String, track: Track?) {
        player.select(type, track?.id)
        val pref = when {
            track == null -> "off"
            track.info.lang == null -> null
            type == "sub" && track.info.kind == SubKind.Signs -> "${track.info.lang}:signs"
            else -> track.info.lang
        }
        lifecycleScope.launch { container.prefs.setTrackPref(type, pref) }
    }

    private fun saveProgress() {
        if (!::player.isInitialized || !player.loaded || player.duration <= 0) return
        val snapSession = sessionState ?: return
        if (!snapSession.isPrivate && !snapSession.belongsTo(container.account)) return
        val ep = snapSession.episodes.getOrNull(playingIndex) ?: return
        markIfWatched(snapSession)
        val entry = WatchEntry(
            animeId = snapSession.anime.id,
            title = snapSession.anime.title,
            poster = snapSession.anime.poster,
            episode = ep.number,
            positionSec = player.position,
            durationSec = player.duration,
            updatedAt = System.currentTimeMillis(),
            episodeId = ep.id,
            episodeLabel = ep.label,
        )
        if (snapSession.isPrivate) {
            container.scope.launch { container.h365.prefs.saveProgress(entry) }
            return
        }
        // Queue auto-delete synchronously so a rapid finish() -> onDestroy() -> flushWatchedDeletes() never misses it.
        if (autoDeleteWatchedEnabled && container.downloads.state.value.isDownloaded(ep.id)) {
            synchronized(deleteOnClose) {
                if (entry.finished) deleteOnClose += ep.id else deleteOnClose -= ep.id
            }
        }
        container.scope.launch {
            container.prefs.saveProgress(entry, snapSession.ownerId) { snapSession.belongsTo(container.account) }
        }
    }

    private fun flushWatchedDeletes(keepEpisodeId: Long? = null) {
        val ids = synchronized(deleteOnClose) {
            val out = deleteOnClose.filter { it != keepEpisodeId }
            deleteOnClose.removeAll(out.toSet())
            out
        }
        ids.forEach { container.downloads.delete(it) }
    }

    // --- picture in picture ------------------------------------------------------------------------------
    private fun action(cmd: String, icon: Int, title: String, req: Int) = RemoteAction(
        Icon.createWithResource(this, icon), title, title,
        PendingIntent.getBroadcast(
            this, req, Intent(PIP_ACTION).setPackage(packageName).putExtra("cmd", cmd),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        ),
    )

    private fun pipParams(): PictureInPictureParams = PictureInPictureParams.Builder()
        .setAspectRatio(pipAspect())
        .apply { videoRect?.let { r -> setSourceRectHint(visible(r)) } }
        .setActions(
            listOf(
                action("back", android.R.drawable.ic_media_rew, "−$seekStep секунд", 1),
                if (player.paused || player.ended) action("toggle", android.R.drawable.ic_media_play, "Играть", 2)
                else action("toggle", android.R.drawable.ic_media_pause, "Пауза", 2),
                action("fwd", android.R.drawable.ic_media_ff, "+$seekStep секунд", 3),
            )
        )
        .apply {
            if (Build.VERSION.SDK_INT >= 31) {
                setAutoEnterEnabled(canAutoEnterPip(player.loaded, player.paused, player.ended, isPrivate = sessionState?.isPrivate == true))
                    .setSeamlessResizeEnabled(true)
            }
        }
        .build()

    /** The video's own shape, kept inside the range Android accepts for PiP windows. */
    private fun pipAspect(): Rational {
        val w = player.videoW.takeIf { it > 0 } ?: 16
        val h = player.videoH.takeIf { it > 0 } ?: 9
        val r = (w.toDouble() / h).coerceIn(0.42, 2.38)
        return Rational((r * 1000).toInt(), 1000)
    }

    /** The source hint must lie inside the window; a "fill" view can overflow the screen edges. */
    private fun visible(r: android.graphics.Rect): android.graphics.Rect {
        val wm = window.decorView
        return android.graphics.Rect(maxOf(r.left, 0), maxOf(r.top, 0), minOf(r.right, wm.width), minOf(r.bottom, wm.height))
    }

    private fun updatePipParams() { if (::player.isInitialized) runCatching { setPictureInPictureParams(pipParams()) } }

    /** Debounced PiP update so layout animations never flood SystemUI with 60–120 Binder IPC calls per second. */
    private fun schedulePipUpdate() {
        pipUpdateJob?.cancel()
        pipUpdateJob = lifecycleScope.launch {
            delay(80)
            updatePipParams()
        }
    }

    /** What the system's media controls and headphone buttons see: this title, this episode, playing or not. */
    private fun syncMedia() {
        if (!::media.isInitialized || sessionState == null) return
        if (session.isPrivate) {
            media.update(
                title = "Видео",
                subtitle = "",
                playing = player.loaded && !player.paused && !player.ended,
                position = player.position, duration = player.duration,
                hasNext = index + 1 < session.episodes.size, hasPrevious = index > 0,
            )
            return
        }
        val ep = session.episodes.getOrNull(index)
        media.update(
            title = session.anime.title,
            subtitle = listOfNotNull(
                ep?.takeIf { session.episodes.size > 1 || (ep.number > 0 && ep.episodeFull.contains("сери", ignoreCase = true)) }?.label,
                stream.current?.author,
            ).joinToString(" · "),
            playing = player.loaded && !player.paused && !player.ended,
            position = player.position, duration = player.duration,
            hasNext = index + 1 < session.episodes.size, hasPrevious = index > 0,
        )
    }

    private fun enterPip() { runCatching { enterPictureInPictureMode(pipParams()) } }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (sessionState?.isPrivate == true) {
            if (::player.isInitialized && player.loaded) player.pause(true)
            return
        }
        // Android 12+ enters PiP on its own (setAutoEnterEnabled); older versions need a nudge.
        if (Build.VERSION.SDK_INT < 31 && canAutoEnterPip(player.loaded, player.paused, player.ended)) enterPip()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        val entering = isInPictureInPictureMode && !inPip
        val exiting = !isInPictureInPictureMode && inPip
        inPip = isInPictureInPictureMode
        if (entering) {
            savedWindowBrightness = window.attributes.screenBrightness
            if (savedWindowBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
            }
        } else if (exiting) {
            if (savedWindowBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                window.attributes = window.attributes.apply { screenBrightness = savedWindowBrightness }
            }
            hideSystemBars()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !inPip) hideSystemBars()
    }

    override fun onStart() {
        super.onStart()
        backgrounded = false
        if (!inPip) hideSystemBars()
        if (::media.isInitialized) { media.activate(); syncMedia() }
        if (pendingResumeReload && sessionState != null) {
            pendingResumeReload = false
            val at = resumeReloadAt
            val keepPaused = resumeReloadPaused
            resumeReloadAt = null
            resumeReloadPaused = false
            loadEpisode(
                index,
                resumeAt = at,
                height = stream.height.takeIf { it > 0 && !stream.offline },
                keep = true,
                preservePaused = keepPaused,
                fromRecover = true,
            )
        }
    }

    override fun onPause() {
        super.onPause()
        if (::player.isInitialized) {
            saveProgress()
            if (isFinishing) {
                player.pause(true)
                flushWatchedDeletes()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        backgrounded = true
        if (!inPip && !isFinishing && sessionState?.isPrivate == true && container.h365.autoLockOnBackground.value) {
            container.h365.autoLockedFromPlayer = true
            container.h365.clearImageMemoryCache()
            if (container.session?.isPrivate == true) container.session = null
            finish()
            return
        }
        if (!inPip) {
            if (!isFinishing && (openFallbackJob?.isActive == true || recoverJob?.isActive == true || (reconnecting && !player.loaded))) {
                pendingResumeReload = true
                val loaded = ::player.isInitialized && player.loaded
                val curPos = if (::player.isInitialized) player.position else 0.0
                val curPaused = if (::player.isInitialized) player.paused else false
                resumeReloadAt = resolveResumePosition(loaded, curPos, resumeReloadAt, streamStart)
                resumeReloadPaused = resolvePreservePaused(loaded, curPaused, streamPaused)
                loadJob?.cancel()
            }
            openJob?.cancel()
            openFallbackJob?.cancel()
            recoverJob?.cancel()
        }
        if (::player.isInitialized) {
            if (!isFinishing) saveProgress()
            player.pause(true)
        }
        if (::media.isInitialized) media.deactivate()
        // onStop while in PiP with screen still on means the user dismissed the floating window;
        // turning off the screen with the power button should pause without killing the player.
        val interactive = getSystemService(PowerManager::class.java)?.isInteractive != false
        if (shouldFinishOnStop(inPip, interactive)) finish()
    }

    /**
     * Leaving the player: on HyperOS/MIUI devices bring the system bars back here before returning to portrait
     * and trigger a single portrait re-seat so the gesture line isn't left mid-screen.
     */
    override fun finish() {
        val xiaomi = app.neifur.core.isXiaomiDevice()
        if (xiaomi && !inPip) {
            WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
        }
        container.reseatBars = !inPip && xiaomi
        super.finish()
        if (Build.VERSION.SDK_INT < 34) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (sessionState != null) saveSession()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (!inPip && ::player.isInitialized) {
            when (keyCode) {
                KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> if (event.repeatCount == 0 && player.loaded) {
                    player.toggle(); return true
                }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> if (player.loaded) {
                    player.seekBy(-seekStep.toDouble()); return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> if (player.loaded) {
                    player.seekBy(seekStep.toDouble()); return true
                }
                KeyEvent.KEYCODE_F -> if (event.repeatCount == 0 && player.loaded) {
                    player.changeFill(!player.fill); return true
                }
                KeyEvent.KEYCODE_S -> if (event.repeatCount == 0 && player.loaded && !player.ended) {
                    val active = player.chapterAt(player.position)
                    if (active != null && active.first.kind in setOf(ChapterKind.Opening, ChapterKind.Ending, ChapterKind.Recap)) {
                        player.seekTo(active.second + 0.1, exact = true)
                    } else if (player.duration > 180.0) {
                        player.seekBy(JUMP_SECONDS.toDouble())
                    }
                    return true
                }
                KeyEvent.KEYCODE_N -> if (event.repeatCount == 0 && sessionState != null && index + 1 < session.episodes.size) {
                    loadEpisode(index + 1); return true
                }
                KeyEvent.KEYCODE_P -> if (event.repeatCount == 0 && sessionState != null && index > 0) {
                    loadEpisode(index - 1); return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    /** The session (title, episodes, where we are, chosen studio), kept in a file: the episode list can be long. */
    private fun saveSession() = runCatching {
        if (session.isPrivate) {
            java.io.File(cacheDir, SESSION_FILE).delete()
            return@runCatching
        }
        if (!session.belongsTo(container.account)) return@runCatching
        val o = kotlinx.serialization.json.buildJsonObject {
            put("owner", kotlinx.serialization.json.JsonPrimitive(session.ownerId?.toString() ?: "guest"))
            put("id", kotlinx.serialization.json.JsonPrimitive(session.anime.id))
            put("malId", kotlinx.serialization.json.JsonPrimitive(resolvedMalId.takeIf { it > 0L } ?: session.anime.malId))
            put("title", kotlinx.serialization.json.JsonPrimitive(session.anime.title))
            put("poster", kotlinx.serialization.json.JsonPrimitive(session.anime.poster))
            put("index", kotlinx.serialization.json.JsonPrimitive(index))
            put("pick", kotlinx.serialization.json.JsonPrimitive(pick))
            put("pickName", kotlinx.serialization.json.JsonPrimitive(pickName))
            put("episodes", app.neifur.core.AppJson.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(Episode.serializer()), session.episodes))
        }
        java.io.File(cacheDir, SESSION_FILE).writeText(o.toString())
    }

    private fun restoreSession(): PlaySession? = runCatching {
        val o = app.neifur.core.AppJson.parseToJsonElement(java.io.File(cacheDir, SESSION_FILE).readText()).jsonObject
        fun str(k: String) = (o[k] as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content
        // Generations are process-local. Only rebind a persisted identity, never an old unowned snapshot.
        val owner = str("owner") ?: return null
        val ownerId = if (owner == "guest") null else owner.toLongOrNull() ?: return null
        val malId = (o["malId"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toLongOrNull() ?: 0L
        val eps = app.neifur.core.AppJson.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(Episode.serializer()), o["episodes"]!!)
        PlaySession(
            AnimeStub(str("id")!!, str("title").orEmpty(), str("poster"), malId = malId), eps,
            (o["index"] as kotlinx.serialization.json.JsonPrimitive).content.toInt(), str("pick"), str("pickName"),
            ownerId, container.account.generation,
        )
    }.getOrNull()

    override fun onDestroy() {
        clearPrefetch()
        aniSkipJob?.cancel()
        if (sessionState?.isPrivate == true) {
            runCatching { java.io.File(cacheDir, "h365_subs").deleteRecursively() }
        }
        runCatching { unregisterReceiver(pipReceiver) }
        runCatching { unregisterReceiver(noisyReceiver) }
        if (::media.isInitialized) media.release()
        if (::player.isInitialized) player.release()
        flushWatchedDeletes()
        super.onDestroy()
    }

    companion object {
        private const val PIP_ACTION = "app.neifur.PIP_CONTROL"
        /** The player's state kept across process death; another account signing in drops it. */
        const val SESSION_FILE = "player_session.json"
    }
}
