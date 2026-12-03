package app.neifur.player

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.DynamicsProcessing
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Surface
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.neifur.BuildConfig
import app.neifur.R
import app.neifur.core.USER_AGENT
import dev.jdtech.mpv.MPVLib
import java.io.File
import kotlin.math.abs

data class Track(
    val id: Int,
    val type: String,
    val title: String?,
    val lang: String?,
    val codec: String?,
    val selected: Boolean,
    val default: Boolean = false,
    val forced: Boolean = false,
    val external: Boolean = false,
    val channels: Int? = null,
) {
    val info: TrackInfo by lazy { TrackNames.describe(this) }

    val codecLabel: String?
        get() = when (codec?.lowercase()) {
            null -> null
            "subrip" -> "SRT"; "hdmv_pgs_subtitle" -> "PGS"; "dvd_subtitle" -> "VobSub"; "webvtt" -> "VTT"
            "eac3" -> "E-AC-3"; "ac3" -> "AC-3"; "truehd" -> "TrueHD"
            else -> codec.uppercase()
        }

    val channelLabel: String?
        get() = when (channels) { null, 0 -> null; 1 -> "Моно"; 2 -> "2.0"; 6 -> "5.1"; 8 -> "7.1"; else -> "$channels кан." }
}

/** A chapter mark from the file (or verified AniSkip segments); names like "Opening" let the player offer a skip. */
data class Chapter(
    val start: Double,
    val title: String,
    val kind: ChapterKind = ChapterKind.of(title),
)

enum class ChapterKind {
    Opening, Ending, Preview, Recap, Other;

    companion object {
        private val OP = Regex("""(?i)(?<![a-z])(op\d*|opening|intro|オープニング|片头|片頭)(?![a-z])""")
        private val ED = Regex("""(?i)(?<![a-z])(ed\d*|ending|outro|credits|エンディング|片尾)(?![a-z])""")
        private val PV = Regex("""(?i)(?<![a-z])(preview|next episode|次回予告|予告)(?![a-z])""")
        fun of(t: String) = when {
            OP.containsMatchIn(t) -> Opening
            ED.containsMatchIn(t) -> Ending
            PV.containsMatchIn(t) -> Preview
            else -> Other
        }
    }
}

/** Clamps a seek target to valid bounds, or returns null when duration is not known yet. */
internal fun clampSeekTarget(sec: Double, duration: Double): Double? {
    if (duration <= 0.0) return null
    return sec.coerceIn(0.0, (duration - 0.5).coerceAtLeast(0.0))
}

/** True when a rapid numeric property update changed less than [threshold] since the last emitted value. */
internal fun shouldThrottle(value: Double, last: Double, threshold: Double): Boolean =
    last >= 0.0 && abs(value - last) < threshold

/**
 * Thin, main-thread-friendly wrapper around libmpv. mpv renders ASS/SSA with libass (styles, embedded
 * fonts, karaoke) and decodes practically everything fansub groups ship, which is why it's here
 * instead of ExoPlayer.
 */
class MpvPlayer(context: Context) : MPVLib.EventObserver {
    private val main = Handler(Looper.getMainLooper())
    private val mpv: MPVLib = MPVLib.create(context.applicationContext) ?: error("libmpv failed to start")
    @Volatile private var released = false

    var position by mutableDoubleStateOf(0.0); private set
    var duration by mutableDoubleStateOf(0.0); private set
    var buffered by mutableDoubleStateOf(0.0); private set
    var paused by mutableStateOf(false); private set
    var buffering by mutableStateOf(true); private set
    var loaded by mutableStateOf(false); private set
    /** True once the current video has rendered to an active VO surface — hides stale frames while switching/resuming. */
    var videoReady by mutableStateOf(false); private set
    var ended by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set
    var speed by mutableDoubleStateOf(1.0); private set
    var tracks by mutableStateOf<List<Track>>(emptyList()); private set
    var chapters by mutableStateOf<List<Chapter>>(emptyList()); private set
    var subScale by mutableDoubleStateOf(1.0); private set
    var subDelay by mutableDoubleStateOf(0.0); private set
    var fill by mutableStateOf(false); private set
    /** Display size of the video (after aspect correction); 0 until the first frame is known. */
    var videoW by mutableIntStateOf(0); private set
    var videoH by mutableIntStateOf(0); private set

    /** Called once per file when its tracks are known — the place to apply remembered language choices. */
    var onFileLoaded: (() -> Unit)? = null

    /** The file failed to open before playback started — lets PlayerActivity try fallback URLs or switch video channel. */
    var onOpenFailed: (() -> Unit)? = null

    /** The stream broke after it had started (expired link, dropped connection). */
    var onStreamError: (() -> Unit)? = null

    private val audioSessionId: Int
    private var normalizer: DynamicsProcessing? = null

    init {
        audioSessionId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                (context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager)
                    ?.generateAudioSessionId()
                    ?.takeIf { it != AudioManager.ERROR && it > 0 } ?: 0
            }.getOrDefault(0)
        } else 0
        // libass needs a fallback font for subtitles that don't embed their own: <config-dir>/subfont.ttf.
        val dir = File(context.filesDir, "mpv").apply { mkdirs() }
        // A static SemiBold cut of Manrope: libass mis-spaces a variable font when a style asks for bold (words ran
        // together). Rewritten only when missing or on app upgrade, avoiding main-thread reads during normal opens.
        val font = File(dir, "subfont.ttf")
        val fontVer = File(dir, "subfont.ver")
        val appVer = app.neifur.BuildConfig.VERSION_CODE.toString()
        if (!font.exists() || font.length() == 0L || runCatching { fontVer.readText() }.getOrNull() != appVer) {
            runCatching {
                val bundled = context.resources.openRawResource(R.raw.subfont).use { it.readBytes() }
                if (font.length() != bundled.size.toLong()) font.writeBytes(bundled)
                fontVer.writeText(appVer)
            }
        }
        fun opt(k: String, v: String) = mpv.setOptionString(k, v)
        // config=yes is required so libmpv loads <config-dir>/subfont.ttf for libass (sub-font-provider=none disables system fonts).
        opt("config", "yes"); opt("config-dir", dir.absolutePath)
        opt("profile", "fast")
        // Keep vo=null until SurfaceView reports a valid landscape size so OpenGL never renders into a stale/portrait viewport.
        opt("vo", "null"); opt("gpu-context", "android"); opt("opengl-es", "yes")
        // mediacodec-copy keeps the decoded frame in mpv memory so pausing, locking the screen or recreating the surface
        // redraws the exact paused frame immediately without waiting for a new decoder keyframe.
        opt("hwdec", "mediacodec-copy"); opt("hwdec-codecs", "h264,hevc,mpeg4,mpeg2video,vp8,vp9,av1")
        opt("audio-channels", "stereo")
        if (audioSessionId > 0) {
            opt("ao", "aaudio,audiotrack,opensles")
            opt("aaudio-session-id", audioSessionId.toString())
        } else {
            opt("ao", "audiotrack,opensles")
        }
        opt("force-window", "no"); opt("idle", "yes"); opt("keep-open", "yes")
        opt("hr-seek", "yes"); opt("hr-seek-framedrop", "yes")
        opt("cache", "yes"); opt("cache-secs", "120"); opt("demuxer-max-bytes", "64MiB"); opt("demuxer-max-back-bytes", "24MiB")
        opt("network-timeout", "12"); opt("user-agent", USER_AGENT)
        opt("stream-lavf-o", "reconnect=1,reconnect_streamed=1,reconnect_delay_max=5")
        opt("alang", "ja,jpn,jp"); opt("slang", "ru,rus,en,eng"); opt("subs-fallback", "yes")
        // External subtitles are always added explicitly via sub-add; fuzzy auto-load duplicates downloaded .ass files.
        opt("sub-auto", "no"); opt("sub-font", "Manrope"); opt("sub-scale-with-window", "yes")
        opt("embeddedfonts", "yes"); opt("sub-fix-timing", "no")
        // No system fonts: on Xiaomi, libass picked a clock font (MiClockTibetan) for missing families and lost every space.
        // Fonts embedded in the file still win; anything else falls back to our own subfont.ttf.
        opt("sub-font-provider", "none")
        opt("screenshot-directory", dir.absolutePath)
        mpv.init()
        mpv.addObserver(this)
        val F = MPVLib.MpvFormat
        mapOf(
            "time-pos" to F.MPV_FORMAT_DOUBLE, "duration" to F.MPV_FORMAT_DOUBLE, "demuxer-cache-time" to F.MPV_FORMAT_DOUBLE,
            "pause" to F.MPV_FORMAT_FLAG, "paused-for-cache" to F.MPV_FORMAT_FLAG, "eof-reached" to F.MPV_FORMAT_FLAG,
            "seeking" to F.MPV_FORMAT_FLAG, "speed" to F.MPV_FORMAT_DOUBLE, "track-list" to F.MPV_FORMAT_NONE,
            "chapter-list" to F.MPV_FORMAT_NONE, "dwidth" to F.MPV_FORMAT_INT64, "dheight" to F.MPV_FORMAT_INT64,
        ).forEach { (k, f) -> mpv.observeProperty(k, f) }
    }

    // --- surface -------------------------------------------------------------------------------------
    private var surfaceAttached = false
    private var surfaceSized = false
    private var voEnabled = false
    private var portraitHold = false
    private var surfaceW = 0
    private var surfaceH = 0
    /** Local files open faster than SurfaceView creates its buffer; wait until both surface and size exist. */
    private var pendingLoad: (() -> Unit)? = null
    private var revealTask: Runnable? = null

    /** Holds off VO initialization during the ~50 ms portrait->landscape window rotation on phones (launch / lockscreen). */
    fun setPortraitTransition(inPortrait: Boolean) {
        if (released || portraitHold == inPortrait) return
        portraitHold = inPortrait
        if (!inPortrait && surfaceAttached && surfaceSized && surfaceW > 0 && surfaceH > 0) {
            mpv.setPropertyString("android-surface-size", "${surfaceW}x$surfaceH")
            enableVoAndFlush()
        }
    }

    fun attach(surface: Surface) {
        if (released) return
        mpv.attachSurface(surface)
        surfaceAttached = true
        if (surfaceSized && !portraitHold) enableVoAndFlush()
    }

    fun resize(w: Int, h: Int) {
        if (released || w <= 0 || h <= 0) return
        val changed = w != surfaceW || h != surfaceH || !surfaceSized
        surfaceW = w
        surfaceH = h
        surfaceSized = true
        if (!portraitHold) {
            if (changed) mpv.setPropertyString("android-surface-size", "${w}x$h")
            if (surfaceAttached) enableVoAndFlush()
        }
    }

    private fun enableVoAndFlush() {
        if (released || !surfaceAttached || !surfaceSized || portraitHold) return
        if (!voEnabled) {
            mpv.setPropertyString("android-surface-size", "${surfaceW}x$surfaceH")
            mpv.setPropertyString("force-window", "yes")
            mpv.setPropertyString("vo", "gpu")
            voEnabled = true
            if (loaded && !videoReady) scheduleVideoReveal(80L)
        }
        val run = pendingLoad ?: return
        pendingLoad = null
        run()
    }

    private fun scheduleVideoReveal(delayMs: Long) {
        revealTask?.let { main.removeCallbacks(it) }
        val gen = loadGen
        val task = Runnable {
            revealTask = null
            if (!released && loadGen == gen && loaded && voEnabled) {
                if (!seeking && !cacheWait) videoReady = true
                else scheduleVideoReveal(200L)
            }
        }
        revealTask = task
        main.postDelayed(task, delayMs)
    }

    private fun cancelVideoReveal() {
        revealTask?.let { main.removeCallbacks(it) }
        revealTask = null
    }

    /** Shrinks the picture area from the right (fraction of the width), e.g. to make room for a side panel. */
    fun setRightMargin(fraction: Double) { if (!released) mpv.setPropertyDouble("video-margin-ratio-right", fraction) }

    fun detach() {
        if (released) return
        cancelVideoReveal()
        surfaceAttached = false
        surfaceSized = false
        voEnabled = false
        surfaceW = 0
        surfaceH = 0
        mpv.setPropertyString("vo", "null")
        mpv.setPropertyString("force-window", "no")
        mpv.detachSurface()
    }

    // --- control -------------------------------------------------------------------------------------
    /** A file is open or opening; replacing it makes mpv emit END_FILE for the old one first. */
    private var active = false
    @Volatile private var loadGen = 0
    /** Number of files currently submitted to libmpv whose END_FILE has not arrived yet. */
    private var mpvOpenCount = 0
    private var skipEndFile = 0
    private var cacheWait = false
    private var seeking = false
    private var pendingPrefsGen = -1
    private var prefsFallbackTask: Runnable? = null

    /** An external subtitle file to attach once the video opens (Anime 365 serves subtitles separately). */
    private var pendingSub: Triple<String, String, String>? = null

    /** [subtitles] is (file, title, language): the title and language name the track in the subtitle list. */
    fun load(
        url: String,
        startAt: Double,
        subtitles: Triple<String, String, String>? = null,
        referrer: String? = null,
        shouldStartPaused: () -> Boolean = { false },
    ) {
        if (released) return
        cancelVideoReveal()
        cancelPrefsFallback()
        loadGen++
        val gen = loadGen
        pendingSub = subtitles
        pendingLoad = null
        active = true
        loaded = false; videoReady = false; ended = false; failed = false; buffering = true
        cacheWait = false; seeking = false
        position = startAt; duration = 0.0; buffered = 0.0
        lastPos = -1.0; lastBuffered = -1.0
        tracks = emptyList(); embeddedChapters = emptyList(); externalChapters = emptyList(); chapters = emptyList()
        val startNow = {
            if (!released && active && loadGen == gen) {
                if (mpvOpenCount > 0) skipEndFile += mpvOpenCount
                mpvOpenCount = 1
                mpv.setPropertyString("referrer", referrer.orEmpty())
                mpv.setOptionString("start", if (startAt > 0.5) String.format(java.util.Locale.US, "%.2f", startAt) else "none")
                mpv.command(arrayOf("loadfile", url, "replace"))
                mpv.setPropertyBoolean("pause", shouldStartPaused())
            }
        }
        if (surfaceAttached && surfaceSized && voEnabled) startNow() else pendingLoad = startNow
    }

    /**
     * Drops the open file while the next one is being looked up: the old episode must not keep playing (and
     * counting as watched) under the new episode's number.
     */
    fun stop() {
        if (released) return
        cancelVideoReveal()
        cancelPrefsFallback()
        loadGen++
        pendingLoad = null
        pendingSub = null
        val hadOpen = mpvOpenCount > 0
        if (hadOpen) {
            skipEndFile += mpvOpenCount
            mpvOpenCount = 0
        }
        active = false
        loaded = false; videoReady = false; ended = false; failed = false; buffering = true
        cacheWait = false; seeking = false
        position = 0.0; duration = 0.0; buffered = 0.0
        lastPos = -1.0; lastBuffered = -1.0
        videoW = 0; videoH = 0
        tracks = emptyList(); embeddedChapters = emptyList(); externalChapters = emptyList(); chapters = emptyList()
        if (subDelay != 0.0) changeSubDelay(0.0)
        if (hadOpen) mpv.command(arrayOf("stop"))
    }

    /** Voice-overs are Russian tracks; subtitle and raw releases keep the Japanese audio first. */
    fun preferAudio(langs: String) { if (!released) mpv.setPropertyString("alang", langs) }

    fun pause(p: Boolean) {
        if (released) return
        if (!p && ended) seekTo(0.0, exact = true)
        mpv.setPropertyBoolean("pause", p)
    }

    fun toggle() = pause(!paused)

    fun seekTo(sec: Double, exact: Boolean = true) {
        if (released || !loaded) return
        val t = clampSeekTarget(sec, duration) ?: return
        ended = false
        seeking = true
        position = t
        lastPos = -1.0
        val mode = if (exact) "absolute+exact" else "absolute+keyframes"
        mpv.command(arrayOf("seek", String.format(java.util.Locale.US, "%.3f", t), mode))
    }

    fun seekBy(delta: Double) = seekTo(position + delta, exact = true)

    fun changeSpeed(v: Double) { if (!released) { speed = v; mpv.setPropertyDouble("speed", v) } }

    fun select(type: String, id: Int?) {
        if (released) return
        val gen = loadGen
        mpv.setPropertyString(if (type == "audio") "aid" else "sid", id?.toString() ?: "no")
        // Reflect the choice at once; mpv's own track-list update follows and confirms it.
        tracks = tracks.map { if (it.type == type) it.copy(selected = it.id == id) else it }
        main.postDelayed({ if (!released && loadGen == gen) readTracks() }, 150)
    }

    fun changeSubScale(v: Double) { if (!released) { subScale = v; mpv.setPropertyDouble("sub-scale", v) } }

    fun changeSubDelay(v: Double) {
        if (released) return
        subDelay = Math.round(v * 10) / 10.0
        mpv.setPropertyDouble("sub-delay", subDelay)
    }

    /** Fill the screen by cropping (for 16:9 video on a taller display) instead of letterboxing. */
    fun changeFill(on: Boolean) { fill = on }

    private var lastSubPos = 100
    private var lastNormalize: Boolean? = null
    private var wantNormalize: Boolean = false
    private var embeddedChapters: List<Chapter> = emptyList()
    private var externalChapters: List<Chapter> = emptyList()

    /** Lifts subtitles cleanly above the cropped bottom edge when Fill crops a 16:9 picture on a taller display. */
    fun setSubPos(pos: Int) {
        if (released) return
        val clamped = pos.coerceIn(50, 100)
        if (clamped == lastSubPos) return
        lastSubPos = clamped
        mpv.setPropertyInt("sub-pos", clamped)
    }

    /** Dynamic range compression via Android's native DynamicsProcessing DSP (libmpv's stripped libavfilter has no audio filters). */
    fun setAudioNormalize(on: Boolean) {
        if (released) return
        wantNormalize = on
        if (lastNormalize == on && (!on || normalizer != null)) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || audioSessionId <= 0) return
        if (applyNormalizerApi28(on)) lastNormalize = on
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun ensureNormalizerAttached() {
        if (!wantNormalize || released || Build.VERSION.SDK_INT < Build.VERSION_CODES.P || audioSessionId <= 0) return
        if (normalizer == null || lastNormalize != true) {
            if (applyNormalizerApi28(true)) lastNormalize = true
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun applyNormalizerApi28(on: Boolean): Boolean {
        if (!on) {
            runCatching { normalizer?.enabled = false }
            runCatching { normalizer?.release() }
            normalizer = null
            return true
        }
        return runCatching {
            val dp = normalizer ?: buildNormalizerApi28(audioSessionId).also { normalizer = it }
            dp.enabled = true
            true
        }.getOrElse {
            runCatching { normalizer?.release() }
            normalizer = null
            false
        }
    }

    @RequiresApi(Build.VERSION_CODES.P)
    private fun buildNormalizerApi28(sessionId: Int): DynamicsProcessing {
        val cfg = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_TIME_RESOLUTION,
            2,
            false, 0,
            true, 1,
            false, 0,
            true,
        ).build()
        val band = DynamicsProcessing.MbcBand(
            /* enabled = */ true,
            /* cutoffFrequency = */ 20_000f,
            /* attackTime = */ 15f,
            /* releaseTime = */ 220f,
            /* ratio = */ 3.5f,
            /* threshold = */ -26f,
            /* kneeWidth = */ 8f,
            /* noiseGateThreshold = */ -65f,
            /* expanderRatio = */ 1.5f,
            /* preGain = */ 0f,
            /* postGain = */ 8f,
        )
        val mbc = DynamicsProcessing.Mbc(/* inUse = */ true, /* enabled = */ true, /* bandCount = */ 1)
        mbc.setBand(0, band)
        cfg.setMbcAllChannelsTo(mbc)
        cfg.setLimiterAllChannelsTo(
            DynamicsProcessing.Limiter(
                /* inUse = */ true,
                /* enabled = */ true,
                /* linkGroup = */ 0,
                /* attackTime = */ 1f,
                /* releaseTime = */ 60f,
                /* ratio = */ 10f,
                /* threshold = */ -1.5f,
                /* postGain = */ 0f,
            ),
        )
        return DynamicsProcessing(0, sessionId, cfg)
    }

    /** Supplies verified external skip chapters (AniSkip); embedded MKV chapters always take priority. */
    fun setExternalChapters(list: List<Chapter>) {
        if (released) return
        externalChapters = list
        if (embeddedChapters.isEmpty()) chapters = list
    }

    /** Marks the current open attempt as failed once all fallback URLs / channel switches are exhausted. */
    fun markOpenFailed() {
        if (released) return
        active = false
        loaded = false
        videoReady = false
        buffering = false
        failed = true
    }

    fun release() {
        if (released) return
        released = true
        active = false
        loaded = false
        videoReady = false
        onFileLoaded = null; onOpenFailed = null; onStreamError = null
        runCatching { normalizer?.enabled = false }
        runCatching { normalizer?.release() }
        normalizer = null
        runCatching { mpv.removeObserver(this) }
        runCatching { mpv.command(arrayOf("stop")) }
        runCatching { mpv.destroy() }
        // Clear pending UI callbacks only AFTER mpv.destroy() joins the native event thread.
        main.removeCallbacksAndMessages(null)
    }

    /** The chapter playing now, if the file has chapters. */
    fun chapterAt(t: Double): Pair<Chapter, Double>? {
        val list = chapters
        val i = list.indexOfLast { it.start <= t + 0.05 }
        if (i < 0) return null
        val end = list.getOrNull(i + 1)?.start ?: duration
        return list[i] to end
    }

    private fun cancelPrefsFallback() {
        prefsFallbackTask?.let { main.removeCallbacks(it) }
        prefsFallbackTask = null
        pendingPrefsGen = -1
    }

    private fun firePendingPrefs() {
        if (released || pendingPrefsGen != loadGen) return
        cancelPrefsFallback()
        onFileLoaded?.invoke()
    }

    private fun readTracks() {
        if (released) return
        val n = mpv.getPropertyInt("track-list/count") ?: 0
        tracks = (0 until n).mapNotNull { i ->
            val p = "track-list/$i"
            val type = mpv.getPropertyString("$p/type") ?: return@mapNotNull null
            if (type != "audio" && type != "sub") return@mapNotNull null
            Track(
                id = mpv.getPropertyInt("$p/id") ?: return@mapNotNull null, type = type,
                title = mpv.getPropertyString("$p/title"), lang = mpv.getPropertyString("$p/lang"),
                codec = mpv.getPropertyString("$p/codec"), selected = mpv.getPropertyBoolean("$p/selected") == true,
                default = mpv.getPropertyBoolean("$p/default") == true, forced = mpv.getPropertyBoolean("$p/forced") == true,
                external = mpv.getPropertyBoolean("$p/external") == true,
                channels = if (type == "audio") mpv.getPropertyInt("$p/demux-channel-count") else null,
            )
        }
        if (pendingPrefsGen == loadGen && tracks.any { it.type == "sub" && it.external }) {
            firePendingPrefs()
        }
    }

    private fun readChapters() {
        if (released) return
        val n = mpv.getPropertyInt("chapter-list/count") ?: 0
        embeddedChapters = (0 until n).mapNotNull { i ->
            val t = mpv.getPropertyDouble("chapter-list/$i/time") ?: return@mapNotNull null
            Chapter(t, mpv.getPropertyString("chapter-list/$i/title").orEmpty())
        }.sortedBy { it.start }
        chapters = embeddedChapters.ifEmpty { externalChapters }
        if (BuildConfig.DEBUG) android.util.Log.i("NeifurPlayer", "chapters: " + chapters.joinToString { "${it.start.toInt()}s '${it.title}' ${it.kind}" })
    }

    /** Reads the actual decoded video display size (ignoring mpv's 960x540 idle force-window placeholder). */
    private fun syncVideoDimensions() {
        if (released || !active || !loaded) return
        val w = mpv.getPropertyInt("video-params/dw") ?: mpv.getPropertyInt("video-params/w") ?: 0
        val h = mpv.getPropertyInt("video-params/dh") ?: mpv.getPropertyInt("video-params/h") ?: 0
        if (w > 0 && h > 0 && (w != videoW || h != videoH)) {
            videoW = w
            videoH = h
        }
    }

    // --- mpv event thread ----------------------------------------------------------------------------
    @Volatile private var lastPos = -1.0
    @Volatile private var lastBuffered = -1.0

    override fun eventProperty(property: String) {
        if (released) return
        val gen = loadGen
        when (property) {
            "track-list" -> main.post { if (!released && active && gen == loadGen) readTracks() }
            "chapter-list" -> main.post { if (!released && active && gen == loadGen) readChapters() }
        }
    }

    override fun eventProperty(property: String, value: Long) {
        if (released) return
        val gen = loadGen
        when (property) {
            "dwidth", "dheight" -> if (value > 0) main.post { if (!released && gen == loadGen) syncVideoDimensions() }
        }
    }

    override fun eventProperty(property: String, value: Double) {
        if (released) return
        val gen = loadGen
        when (property) {
            "time-pos" -> if (!shouldThrottle(value, lastPos, 0.2)) {
                val advanced = lastPos >= 0.0 && value > lastPos && value - lastPos < 4.0
                lastPos = value
                main.post {
                    if (released || !loaded || gen != loadGen) return@post
                    // Time moving forward in small steps is the ground truth that nothing is stalled:
                    // mpv doesn't always send the matching "seeking=false" after a track switch.
                    if (advanced && !paused) { seeking = false; cacheWait = false; buffering = false }
                    if (!seeking) {
                        position = value
                        if (voEnabled && !videoReady && !cacheWait) { cancelVideoReveal(); videoReady = true }
                    }
                }
            }
            "duration" -> main.post { if (!released && active && gen == loadGen) duration = value }
            "demuxer-cache-time" -> if (!shouldThrottle(value, lastBuffered, 0.5)) {
                lastBuffered = value
                main.post { if (!released && active && gen == loadGen) buffered = value }
            }
            "speed" -> main.post { if (!released) speed = value }
        }
    }

    override fun eventProperty(property: String, value: Boolean) {
        if (released) return
        val gen = loadGen
        main.post {
            if (released || gen != loadGen) return@post
            when (property) {
                "pause" -> paused = value
                // Both flags feed the spinner; one turning off must not hide the other.
                "paused-for-cache" -> { cacheWait = value; buffering = cacheWait || seeking || !loaded }
                "seeking" -> { seeking = value; buffering = cacheWait || seeking || !loaded }
                "eof-reached" -> if (loaded) ended = value
            }
        }
    }

    override fun eventProperty(property: String, value: String) {}

    override fun event(eventId: Int) {
        if (released) return
        when (eventId) {
            MPVLib.MpvEvent.MPV_EVENT_FILE_LOADED -> main.post {
                // While skipEndFile > 0, an older file's END_FILE is still pending, so this FILE_LOADED is stale.
                if (released || !active || skipEndFile > 0) return@post
                loaded = true; buffering = cacheWait || seeking; failed = false
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) ensureNormalizerAttached()
                syncVideoDimensions()
                val sub = pendingSub
                pendingSub = null
                val gen = loadGen
                if (sub != null) {
                    val (file, title, lang) = sub
                    runCatching { mpv.command(arrayOf("sub-add", file, "select", title, lang)) }
                    pendingPrefsGen = gen
                    readTracks()
                    // If the external track isn't in track-list yet, wait briefly for track-list event before applying prefs.
                    if (pendingPrefsGen == gen) {
                        val fallback = Runnable { firePendingPrefs() }
                        prefsFallbackTask = fallback
                        main.postDelayed(fallback, 220L)
                    }
                } else {
                    readTracks()
                    onFileLoaded?.invoke()
                }
                readChapters()
                // Only use a timed curtain reveal when starting paused; during active playback wait for PLAYBACK_RESTART
                // so the video never reveals prematurely over an unfinished seek or spinner.
                if (voEnabled && !videoReady && paused) scheduleVideoReveal(320L)
            }
            MPVLib.MpvEvent.MPV_EVENT_PLAYBACK_RESTART -> main.post {
                if (released || !active || skipEndFile > 0) return@post
                seeking = false
                buffering = cacheWait || !loaded
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) ensureNormalizerAttached()
                if (loaded && voEnabled) {
                    syncVideoDimensions()
                    cancelVideoReveal()
                    videoReady = true
                }
            }
            // With keep-open a normal ending never unloads the file: END_FILE means the open failed or the stream broke.
            MPVLib.MpvEvent.MPV_EVENT_END_FILE -> main.post {
                if (released) return@post
                when {
                    skipEndFile > 0 -> skipEndFile--
                    else -> {
                        mpvOpenCount = (mpvOpenCount - 1).coerceAtLeast(0)
                        when {
                            !active || pendingLoad != null -> {}
                            !loaded -> {
                                val fallback = onOpenFailed
                                if (fallback != null) {
                                    active = false; videoReady = false
                                    fallback()
                                } else {
                                    failed = true; buffering = false; active = false; videoReady = false
                                }
                            }
                            else -> { active = false; loaded = false; videoReady = false; buffering = true; onStreamError?.invoke() }
                        }
                    }
                }
            }
        }
    }
}
