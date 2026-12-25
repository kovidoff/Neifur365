@file:OptIn(ExperimentalLayoutApi::class)

package app.neifur.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoDelete
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowRight
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.neifur.AppIcon
import app.neifur.AppIconManager
import app.neifur.BuildConfig
import app.neifur.Container
import app.neifur.data.SeekStyle
import app.neifur.player.SeekStylePicker
import app.neifur.alerts.EpisodeAlerts
import app.neifur.core.DebugLevel
import app.neifur.core.DebugLog
import app.neifur.core.DebugSummary
import app.neifur.core.GITHUB_REPO_URL
import app.neifur.core.UpdateCheckState
import app.neifur.core.UpdateInfo
import app.neifur.core.buildDebugReport
import app.neifur.core.formatDebugTime
import app.neifur.core.openTelegramChannel
import app.neifur.core.runCatchingCancellable
import app.neifur.data.LabsSettings
import app.neifur.data.NewYearNightOverride
import app.neifur.data.WinterOverride
import app.neifur.data.a365.AccountState
import app.neifur.data.a365.ChannelSpeed
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.MirrorHealth
import app.neifur.data.a365.MirrorOrigin
import app.neifur.data.a365.MirrorStatus
import app.neifur.data.a365.VideoChannel
import app.neifur.data.a365.isAdultMirrorHost
import app.neifur.h365.H365_BUILTIN_MIRRORS
import app.neifur.data.labsSummary
import app.neifur.downloads.formatBytes
import app.neifur.nfViewModel
import app.neifur.seasonal.FestiveGarlandBar
import app.neifur.seasonal.LocalTodayDate
import app.neifur.seasonal.LocalWinterActive
import app.neifur.seasonal.SnowfallOverlay
import app.neifur.seasonal.WinterEvent
import app.neifur.seasonal.WinterWordmarkHat
import app.neifur.seasonal.isInWinterWindow
import app.neifur.seasonal.winterCountdownText
import app.neifur.seasonal.wrappedTargetYear
import app.neifur.ui.*
import coil3.SingletonImageLoader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun normalizeMirrorHost(raw: String): String? {
    val h = raw.trim().removePrefix("https://").removePrefix("http://").substringBefore('/').trimEnd('.').lowercase()
    return if (h.isBlank() || !h.contains('.') || h.contains(' ')) null else h
}

data class SettingsNotice(val text: String, val isError: Boolean = false)

private const val BOOSTY_URL = "https://boosty.to/kovidoff"

/** Subpages under the Settings hub, keeping the main tab concise and easy to scan. */
enum class SettingsSection(val route: String, val title: String, val subtitle: String) {
    Player("player", "Плеер", "Качество видео, субтитры, перемотка и жесты"),
    Translation("translation", "Перевод и студии", "Язык по умолчанию и любимые студии"),
    Alerts("alerts", "Уведомления", "Выход новых серий из ваших списков"),
    Appearance("appearance", "Оформление", "Тема, цвета, Главная и иконка"),
    AppIcon("app_icon", "Иконка приложения", "Вид ярлыка на рабочем столе"),
    Connection("connection", "Подключение и ссылки", "Адреса сайта, каналы видео и открытие ссылок"),
    Data("data", "Память и данные", "Скачанные серии, история и кэш обложек"),
    Support("support", "Поддержка", "Помочь развитию Neifur 365"),
    About("about", "О приложении", "Версия, обновления и ссылки"),
    Debug("debug", "Дебаг", "Меню тестирования"),
    Labs("labs", "Экспериментальные", "Бета-функции и сезонные переключатели"),
    ;

    companion object {
        fun of(route: String?): SettingsSection? = entries.firstOrNull { it.route == route }
    }
}

class SettingsVm(private val c: Container) : ViewModel() {
    private fun <T> Flow<T>.eager(initial: T) = stateIn(viewModelScope, SharingStarted.Eagerly, initial)

    val account = c.account.state
    val lists = c.lists.state
    val online = c.online
    fun refreshLists() = c.lists.refresh(countAiredNow = true)
    var mirrors by mutableStateOf<List<MirrorStatus>?>(null)
        private set
    var mirrorsBusy by mutableStateOf(false)
        private set
    var mirrorInput by mutableStateOf("")
    val mirrorAuto = c.prefs.mirrorAuto.eager(true)
    var cacheBytes by mutableStateOf<Long?>(null)
        private set
    val quality = c.prefs.quality.eager(1080)
    val preferredKind = c.prefs.preferredKind.eager("VoiceRu")
    val history = c.prefs.history.eager(emptyList())
    val subScale = c.prefs.subScaleFlow.eager(1.0)
    val studios = c.prefs.favouriteStudios.eager(emptyList())
    val pickCount = c.prefs.pickCount.eager(0)
    val appearance = c.appearanceState
    val labs = c.labsState
    val winterEnabled = c.winterEnabledState
    val updateState = c.updateState
    val autoCheckUpdates = c.prefs.autoCheckUpdates.eager(true)
    fun setAutoCheckUpdates(on: Boolean) = viewModelScope.launch { c.prefs.setAutoCheckUpdates(on) }
    fun checkUpdates() = viewModelScope.launch { c.updater.checkNow(manual = true) }

    val h365Unlocked = c.h365.unlocked
    val h365FlagSecure = c.h365.flagSecure
    val h365BlurPosters = c.h365.blurPosters
    val h365AutoLock = c.h365.autoLockOnBackground
    val h365QuickEntry = c.h365.quickEntry
    val h365Account = c.h365.account
    val h365Mirror = c.h365.prefs.mirror.eager(H365_BUILTIN_MIRRORS.first())
    var h365Mirrors by mutableStateOf<List<MirrorStatus>?>(null)
        private set
    var h365MirrorsBusy by mutableStateOf(false)
        private set
    fun setH365FlagSecure(on: Boolean) = viewModelScope.launch { c.h365.prefs.setFlagSecure(on) }
    fun setH365BlurPosters(on: Boolean) = viewModelScope.launch { c.h365.prefs.setBlurPosters(on) }
    fun setH365AutoLock(on: Boolean) = viewModelScope.launch { c.h365.prefs.setAutoLockOnBackground(on) }
    fun setH365QuickEntry(on: Boolean) = viewModelScope.launch { c.h365.prefs.setQuickEntry(on) }
    fun checkH365Mirrors() {
        if (h365MirrorsBusy) return
        h365MirrorsBusy = true
        viewModelScope.launch {
            val active = runCatchingCancellable { c.h365.api.host() }.getOrDefault(H365_BUILTIN_MIRRORS.first())
            val list = runCatchingCancellable { c.h365.api.probeAll() }.getOrDefault(emptyList())
                .map { it.copy(active = it.host == active) }
            h365Mirrors = list
            h365MirrorsBusy = false
        }
    }
    fun pickH365Mirror(host: String) = viewModelScope.launch {
        c.h365.api.pick(host)
        h365Mirrors = h365Mirrors?.map { it.copy(active = it.host == host) }
    }
    fun wipeH365() = viewModelScope.launch {
        c.h365.wipeAll()
        h365Mirrors = null
        notice = SettingsNotice("Режим H365 скрыт и очищен")
    }
    /** Address in use, for "open on the site" links. */
    var base by mutableStateOf<String?>(null)
        private set
    var mirrorError by mutableStateOf<String?>(null)
    var notice by mutableStateOf<SettingsNotice?>(null)
    private var mirrorsJob: Job? = null

    init {
        viewModelScope.launch {
            c.prefs.mirror.collect { host ->
                base = runCatchingCancellable {
                    host?.let { "https://$it" } ?: c.a365.baseUrl()
                }.getOrNull()
            }
        }
    }

    // --- video channel (where the account's video links come from): shared with the player and startup ---
    val channel = c.channels.state
    val channelAuto = c.prefs.channelAuto.eager(true)
    fun loadChannels() = viewModelScope.launch { if (c.channels.state.value.setup == null) c.channels.load() }
    fun reloadChannels() = viewModelScope.launch { c.channels.load() }
    fun testChannels() = c.channels.testAll()
    fun pickChannel(ch: VideoChannel) = c.channels.pick(ch)
    fun setChannelAuto(on: Boolean) = c.channels.setAuto(on)

    fun removeStudio(key: String) = viewModelScope.launch { c.prefs.removeFavouriteStudio(key) }
    fun clearPicks() = viewModelScope.launch { c.prefs.clearPicks() }

    fun ensureMirrorsChecked() {
        if (mirrors == null && !mirrorsBusy) checkMirrors()
    }

    fun checkMirrors() {
        mirrorsJob?.cancel()
        mirrorsBusy = true
        mirrorsJob = viewModelScope.launch {
            try {
                runCatchingCancellable {
                    if (c.prefs.mirror.first() == null) c.a365.ensureMirrorWorking()
                    mirrors = c.a365.probeAll().withActive(c.prefs.mirror.first())
                }
            } finally {
                mirrorsBusy = false
            }
        }
    }

    private fun List<MirrorStatus>.withActive(host: String?) = map { it.copy(active = it.host == host) }

    fun pickMirror(host: String) = viewModelScope.launch {
        c.a365.pick(host)
        mirrors = mirrors?.withActive(host)
    }

    fun setAuto(auto: Boolean) = viewModelScope.launch {
        c.prefs.setMirrorAuto(auto)
        if (auto) { c.prefs.setMirror(null); checkMirrors() }
    }

    fun removeMirror(host: String) = viewModelScope.launch {
        c.a365.removeCustom(host)
        mirrors = mirrors?.filterNot { it.host == host }
        if (c.prefs.mirror.first() == null) checkMirrors()
    }

    fun addMirror(): Boolean {
        val h = normalizeMirrorHost(mirrorInput)
        if (h == null) {
            mirrorError = "Введите домен, например anime365.ru"
            return false
        }
        if (isAdultMirrorHost(h)) {
            mirrorError = null
            mirrorInput = ""
            viewModelScope.launch {
                c.h365.unlock()
                notice = SettingsNotice("Скрытый режим H365 разблокирован — карточка ниже")
                checkH365Mirrors()
            }
            return true
        }
        mirrorError = null
        viewModelScope.launch {
            c.prefs.setCustomMirrors((c.prefs.customMirrors.first() + h).distinct())
            mirrorInput = ""
            checkMirrors()
        }
        return true
    }

    fun logout() = c.account.logout()
    fun setQuality(q: Int) = viewModelScope.launch { c.prefs.setQuality(q) }
    fun setKind(k: String) = viewModelScope.launch { c.prefs.setPreferredKind(k) }
    fun setSubScale(v: Double) = viewModelScope.launch { c.prefs.setSubScale(v) }
    val seekStep = c.prefs.seekStep.eager(10)
    val holdBoost = c.prefs.holdBoost.eager(true)
    val sideGestures = c.prefs.sideGestures.eager(true)
    val swipeSeek = c.prefs.swipeSeek.eager(true)
    val autoNext = c.prefs.autoNext.eager(true)
    val seekStyle = c.prefs.seekStyle.eager(SeekStyle.Arc)
    val rememberBrightness = c.prefs.rememberBrightness.eager(false)
    val aniSkip = c.prefs.aniSkip.eager(false)
    val normalizeAudio = c.prefs.normalizeAudio.eager(false)
    val downloadQuality = c.prefs.downloadQuality.eager(0)
    val autoDeleteWatched = c.prefs.autoDeleteWatched.eager(false)
    val wifiOnlyDownloads = c.prefs.wifiOnlyDownloads.eager(false)
    val downloads = c.downloads.state
    val alerts = c.prefs.alerts.eager(false)
    val alertsMyStudio = c.prefs.alertsMyStudio.eager(false)
    fun setSeekStep(v: Int) = viewModelScope.launch { c.prefs.setSeekStep(v) }
    fun setHoldBoost(on: Boolean) = viewModelScope.launch { c.prefs.setHoldBoost(on) }
    fun setSideGestures(on: Boolean) = viewModelScope.launch { c.prefs.setSideGestures(on) }
    fun setSeekStyle(style: SeekStyle) = viewModelScope.launch { c.prefs.setSeekStyle(style) }
    fun setSwipeSeek(on: Boolean) = viewModelScope.launch { c.prefs.setSwipeSeek(on) }
    fun setAutoNext(on: Boolean) = viewModelScope.launch { c.prefs.setAutoNext(on) }
    fun setRememberBrightness(on: Boolean) = viewModelScope.launch { c.prefs.setRememberBrightness(on) }
    fun setAniSkip(on: Boolean) = viewModelScope.launch { c.prefs.setAniSkip(on) }
    fun setNormalizeAudio(on: Boolean) = viewModelScope.launch { c.prefs.setNormalizeAudio(on) }
    fun setDownloadQuality(q: Int) = viewModelScope.launch { c.prefs.setDownloadQuality(q) }
    fun setAutoDeleteWatched(on: Boolean) = viewModelScope.launch { c.prefs.setAutoDeleteWatched(on) }
    fun setWifiOnlyDownloads(on: Boolean) = viewModelScope.launch { c.prefs.setWifiOnlyDownloads(on) }
    fun clearHistory() = viewModelScope.launch { c.prefs.clearHistory() }
    fun showWelcome() = viewModelScope.launch { c.prefs.beginOnboarding() }
    fun updateAppearance(transform: (AppearanceSettings) -> AppearanceSettings) = viewModelScope.launch {
        c.prefs.updateAppearance(transform)
    }
    fun resetAppearance() = viewModelScope.launch { c.prefs.setAppearance(AppearanceSettings()) }
    fun setWinterEnabled(on: Boolean) = viewModelScope.launch { c.prefs.setWinterEnabled(on) }
    fun updateLabs(transform: (LabsSettings) -> LabsSettings) = viewModelScope.launch { c.prefs.updateLabs(transform) }
    fun resetLabs() = viewModelScope.launch { c.prefs.resetLabs() }
    fun resetWrappedDismissed() = viewModelScope.launch { c.prefs.setWrappedDismissed(false) }

    fun exportBackup(ctx: android.content.Context, uri: Uri) = viewModelScope.launch {
        runCatchingCancellable {
            val json = c.prefs.exportBackupJson()
            withContext(Dispatchers.IO) {
                ctx.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                } ?: error("Не удалось открыть файл для записи")
            }
        }.onSuccess {
            notice = SettingsNotice("Резервная копия настроек сохранена")
        }.onFailure {
            notice = SettingsNotice("Не удалось сохранить: ${it.message ?: "ошибка"}", isError = true)
        }
    }

    fun importBackup(ctx: android.content.Context, uri: Uri) = viewModelScope.launch {
        runCatchingCancellable {
            val raw = withContext(Dispatchers.IO) {
                ctx.contentResolver.openInputStream(uri)?.use { readUtf8Bounded(it) }
                    ?: error("Не удалось прочитать файл")
            }
            withContext(Dispatchers.Default) { c.prefs.importBackupJson(raw) }
        }.onSuccess { res ->
            val alertsEnabled = c.prefs.alerts.first()
            EpisodeAlerts.schedule(ctx, alertsEnabled)
            val details = buildList {
                if (res.studios > 0) add("${res.studios} студ.")
                if (res.picks > 0) add("${res.picks} привязок")
                if (res.favorites > 0) add("${res.favorites} избр.")
            }.joinToString(", ")
            notice = SettingsNotice(if (details.isNotEmpty()) "Настройки восстановлены ($details)" else "Настройки восстановлены")
        }.onFailure {
            val msg = if (it is IllegalArgumentException && it.message?.contains("большой") == true) {
                "Файл слишком большой для резервной копии"
            } else {
                "Файл не подходит: проверьте резервную копию Neifur 365"
            }
            notice = SettingsNotice(msg, isError = true)
        }
    }

    fun measureCache(ctx: android.content.Context) = viewModelScope.launch {
        cacheBytes = withContext(Dispatchers.IO) { runCatching { SingletonImageLoader.get(ctx).diskCache?.size }.getOrNull() ?: 0L }
    }

    fun clearCache(ctx: android.content.Context) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            runCatching { SingletonImageLoader.get(ctx).diskCache?.clear() }
            runCatching { SingletonImageLoader.get(ctx).memoryCache?.clear() }
        }
        measureCache(ctx)
    }
}

internal fun readUtf8Bounded(input: java.io.InputStream, maxBytes: Int = 2 * 1024 * 1024): String {
    val out = java.io.ByteArrayOutputStream()
    val buf = ByteArray(8192)
    var total = 0
    while (true) {
        val n = input.read(buf)
        if (n < 0) break
        total += n
        if (total > maxBytes) throw IllegalArgumentException("Файл резервной копии слишком большой")
        out.write(buf, 0, n)
    }
    return out.toString(Charsets.UTF_8.name())
}

/**
 * Settings hub: account hero at the top, followed by grouped category rows with live summaries of the current
 * choices. Each row opens a focused subpage so adding new capabilities never turns Settings into an endless scroll.
 */
@Composable
fun SettingsScreen(
    onOpenSection: (SettingsSection) -> Unit,
    onOpenGenre: (Int) -> Unit = {},
    onOpenWrapped: () -> Unit = {},
    scrollTopSignal: Int = 0,
) {
    val vm = nfViewModel { SettingsVm(it) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    var handledScrollTop by rememberSaveable { mutableIntStateOf(scrollTopSignal) }
    LaunchedEffect(scrollTopSignal) {
        if (handledScrollTop != scrollTopSignal) {
            handledScrollTop = scrollTopSignal
            listState.returnToTop()
        }
    }
    val ctx = LocalContext.current
    val haptics = rememberNfHaptics()
    val winterActive = LocalWinterActive.current
    val acc by vm.account.collectAsStateWithLifecycle()
    val quality by vm.quality.collectAsStateWithLifecycle()
    val kind by vm.preferredKind.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val seekStep by vm.seekStep.collectAsStateWithLifecycle()
    val holdBoost by vm.holdBoost.collectAsStateWithLifecycle()
    val studios by vm.studios.collectAsStateWithLifecycle()
    val alertsOn by vm.alerts.collectAsStateWithLifecycle()
    val alertsMyStudio by vm.alertsMyStudio.collectAsStateWithLifecycle()
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val channel by vm.channel.collectAsStateWithLifecycle()
    val appearance by vm.appearance.collectAsStateWithLifecycle()
    val updateState by vm.updateState.collectAsStateWithLifecycle()
    val availUpdate = (updateState as? UpdateCheckState.Available)?.info
    var alertsPermitted by remember { mutableStateOf(EpisodeAlerts.permitted(ctx)) }
    var confirmLogout by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        alertsPermitted = EpisodeAlerts.permitted(ctx)
        vm.measureCache(ctx)
        onPauseOrDispose {}
    }
    LaunchedEffect(acc) { if (acc is AccountState.SignedIn) vm.loadChannels() }

    val signedIn = acc is AccountState.SignedIn
    val (alertsLine, alertsWarn) = alertsSummary(signedIn, alertsOn, alertsPermitted, alertsMyStudio)
    val activeMirror = vm.mirrors?.firstOrNull { it.active }?.host
        ?: vm.base?.removePrefix("https://")?.substringBefore("/")
    val anyMirrorWorking = vm.mirrors?.any { it.ok }
    val activeChannel = channel.setup?.let { s -> s.channels.firstOrNull { it.id == s.current }?.label }
    val (connLine, connWarn) = connectionSummary(activeMirror, anyMirrorWorking, if (signedIn) activeChannel else null)
    val titleCount = remember(history) { history.distinctBy { it.animeId }.size }

    val padH = rememberScreenLayout().horizontalPadding
    Box(Modifier.fillMaxSize().background(Nf.Ink).statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 720.dp).fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(bottom = bottomBarContentPadding(24.dp)),
        ) {
        item(key = "header") {
            Text("Настройки", style = Type.Display, color = Nf.Text, modifier = Modifier.padding(start = padH, top = 14.dp, end = padH, bottom = 4.dp))
        }

        item(key = "account") { Spacer(Modifier.height(10.dp)); AccountCard(vm, onOpenGenre, onOpenWrapped) { confirmLogout = true } }

        item(key = "group-watch") {
            SectionLabel("Просмотр")
            Card(padding = 6.dp) {
                NavRow(
                    icon = Icons.Rounded.PlayArrow, tint = Nf.Violet, title = SettingsSection.Player.title,
                    summary = playerSummary(quality, seekStep, holdBoost),
                ) { onOpenSection(SettingsSection.Player) }
                RowDivider()
                NavRow(
                    icon = Icons.Rounded.Translate, tint = Nf.Violet, title = SettingsSection.Translation.title,
                    summary = translationSummary(kind, studios.size),
                ) { onOpenSection(SettingsSection.Translation) }
                RowDivider()
                NavRow(
                    icon = Icons.Rounded.NotificationsActive, tint = Nf.Violet, title = SettingsSection.Alerts.title,
                    summary = alertsLine, summaryColor = if (alertsWarn) Nf.Amber else Nf.TextMute,
                    badge = if (alertsWarn) Nf.Amber else null,
                ) { onOpenSection(SettingsSection.Alerts) }
            }
        }

        item(key = "group-app") {
            SectionLabel("Приложение")
            Card(padding = 6.dp) {
                NavRow(
                    icon = Icons.Rounded.Palette, tint = Nf.Violet, title = SettingsSection.Appearance.title,
                    summary = appearanceSummary(appearance),
                ) { onOpenSection(SettingsSection.Appearance) }
                RowDivider()
                NavRow(
                    icon = Icons.Rounded.Public, tint = Nf.Violet, title = SettingsSection.Connection.title,
                    summary = connLine, summaryColor = if (connWarn) Nf.Red else Nf.TextMute,
                    badge = if (connWarn) Nf.Red else null,
                ) { onOpenSection(SettingsSection.Connection) }
                RowDivider()
                NavRow(
                    icon = Icons.Rounded.FolderOpen, tint = Nf.Violet, title = SettingsSection.Data.title,
                    summary = dataSummary(vm.cacheBytes, titleCount, downloads.totalBytes),
                ) { onOpenSection(SettingsSection.Data) }
                RowDivider()
                NavRow(
                    icon = Icons.Rounded.Favorite, tint = Nf.Violet, title = "Поддержать проект",
                    summary = "Boosty · добровольная поддержка автора",
                ) { onOpenSection(SettingsSection.Support) }
                RowDivider()
                NavRow(
                    icon = Icons.Rounded.Info, tint = Nf.Violet, title = SettingsSection.About.title,
                    summary = if (availUpdate != null) "Доступна v${availUpdate.version}" else "Версия ${BuildConfig.VERSION_NAME}",
                    summaryColor = if (availUpdate != null) Nf.Mint else Nf.TextMute,
                    badge = if (availUpdate != null) Nf.Mint else null,
                ) { onOpenSection(SettingsSection.About) }
            }
        }

        item(key = "about") {
            Column(Modifier.fillMaxWidth().padding(top = 30.dp, start = 28.dp, end = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // Hidden entry: five quick taps on the wordmark open the tester/developer Debug screen.
                var taps by remember { mutableIntStateOf(0) }
                var lastTap by remember { mutableLongStateOf(0L) }
                Box(
                    Modifier
                        .graphicsLayer { alpha = 0.75f }
                        .clickable(remember { MutableInteractionSource() }, indication = null) {
                            val now = System.currentTimeMillis()
                            taps = if (now - lastTap < 600) taps + 1 else 1
                            lastTap = now
                            if (taps >= 5) {
                                taps = 0
                                haptics.confirm()
                                onOpenSection(SettingsSection.Debug)
                            }
                        }
                        .padding(
                            start = if (winterActive) 4.dp else 0.dp,
                            top = if (winterActive) 8.dp else 0.dp,
                            end = if (winterActive) 4.dp else 0.dp,
                        ),
                ) {
                    Wordmark()
                }
                Text("Версия ${BuildConfig.VERSION_NAME}", style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(top = 4.dp))
                Text(
                    "Neifur 365 — неофициальный клиент Anime 365. Видео и списки — Anime 365, описания и персонажи — Shikimori.",
                    style = Type.Caption, color = Nf.TextMute, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
    }

    if (confirmLogout) NfDialog(
        title = "Выйти из аккаунта?",
        message = "Смотреть видео можно будет после нового входа. История на телефоне сохранится.",
        confirmText = "Выйти",
        destructive = true,
        onConfirm = { vm.logout(); confirmLogout = false },
        onDismiss = { confirmLogout = false },
    )
}

/** Focused subpage for one category of settings, sharing [SettingsVm] with the hub. */
@Composable
fun SettingsSectionScreen(
    section: SettingsSection,
    owner: ViewModelStoreOwner,
    onDownloads: () -> Unit = {},
    onOpenSection: (SettingsSection) -> Unit = {},
    onOpenWrapped: (Boolean) -> Unit = {},
    onShowNewYear: () -> Unit = {},
    onOpenH365: () -> Unit = {},
    onBack: () -> Unit,
) {
    val vm = nfViewModel(owner = owner) { SettingsVm(it) }
    val ctx = LocalContext.current
    val acc by vm.account.collectAsStateWithLifecycle()
    val quality by vm.quality.collectAsStateWithLifecycle()
    val downloadQuality by vm.downloadQuality.collectAsStateWithLifecycle()
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val kind by vm.preferredKind.collectAsStateWithLifecycle()
    val history by vm.history.collectAsStateWithLifecycle()
    val subScale by vm.subScale.collectAsStateWithLifecycle()
    val seekStep by vm.seekStep.collectAsStateWithLifecycle()
    val holdBoost by vm.holdBoost.collectAsStateWithLifecycle()
    val sideGestures by vm.sideGestures.collectAsStateWithLifecycle()
    val swipeSeek by vm.swipeSeek.collectAsStateWithLifecycle()
    val autoNext by vm.autoNext.collectAsStateWithLifecycle()
    val seekStyle by vm.seekStyle.collectAsStateWithLifecycle()
    val rememberBrightness by vm.rememberBrightness.collectAsStateWithLifecycle()
    val aniSkip by vm.aniSkip.collectAsStateWithLifecycle()
    val normalizeAudio by vm.normalizeAudio.collectAsStateWithLifecycle()
    val autoDeleteWatched by vm.autoDeleteWatched.collectAsStateWithLifecycle()
    val wifiOnlyDownloads by vm.wifiOnlyDownloads.collectAsStateWithLifecycle()
    val studios by vm.studios.collectAsStateWithLifecycle()
    val pickCount by vm.pickCount.collectAsStateWithLifecycle()
    val appearance by vm.appearance.collectAsStateWithLifecycle()
    val labs by vm.labs.collectAsStateWithLifecycle()
    val winterEnabled by vm.winterEnabled.collectAsStateWithLifecycle()
    var activeIcon by remember { mutableStateOf(AppIconManager.current(ctx)) }
    var confirmHistory by remember { mutableStateOf(false) }
    var confirmPicks by remember { mutableStateOf(false) }
    val padH = rememberScreenLayout().horizontalPadding

    if (section == SettingsSection.AppIcon || section == SettingsSection.Appearance) {
        LifecycleResumeEffect(Unit) {
            activeIcon = AppIconManager.current(ctx)
            onPauseOrDispose {}
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportBackup(ctx, uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importBackup(ctx, uri)
    }

    LaunchedEffect(vm.notice) {
        if (vm.notice != null) {
            kotlinx.coroutines.delay(3400)
            vm.notice = null
        }
    }

    if (section == SettingsSection.Data) LaunchedEffect(Unit) { vm.measureCache(ctx) }
    if (section == SettingsSection.Connection) {
        LaunchedEffect(Unit) { vm.ensureMirrorsChecked() }
        LaunchedEffect(acc) { if (acc is AccountState.SignedIn) vm.loadChannels() }
    }
    if (section == SettingsSection.Debug) {
        LaunchedEffect(Unit) { vm.measureCache(ctx) }
        LaunchedEffect(acc) { if (acc is AccountState.SignedIn) vm.loadChannels() }
    }

    Box(Modifier.fillMaxSize().background(Nf.Ink).statusBarsPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
            NfTopBar(
                title = section.title,
                subtitle = section.subtitle,
                onBack = onBack,
                horizontalPadding = padH,
            )
            val listState = key(section) { rememberLazyListState() }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(top = 6.dp, bottom = navBarBottomPadding(24.dp)),
            ) {

        when (section) {
            SettingsSection.Player -> {
                item(key = "video") {
                    Card {
                        SettingTitle("Качество видео", "Если такого нет у перевода, включится ближайшее ниже")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            QualityTile(1080, "Full HD", 3, quality) { vm.setQuality(it) }
                            QualityTile(720, "HD", 2, quality) { vm.setQuality(it) }
                            QualityTile(480, "Экономия", 1, quality) { vm.setQuality(it) }
                        }
                        Divider()
                        SettingTitle("Размер субтитров", null)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val subBgOn = Nf.Violet.copy(alpha = 0.2f).compositeOver(Nf.Surface)
                            val subBgOff = Nf.Ink.compositeOver(Nf.Surface)
                            val subBrOn = Nf.Violet.copy(alpha = 0.55f).compositeOver(Nf.Surface)
                            val subBrOff = Nf.Line.compositeOver(Nf.Surface)
                            listOf(0.8 to "80%", 1.0 to "100%", 1.25 to "125%", 1.5 to "150%").forEachIndexed { i, (v, pct) ->
                                val on = kotlin.math.abs(subScale - v) < 0.01
                                val bg by animateColorAsState(if (on) subBgOn else subBgOff, NfMotion.colorSpec(), label = "sz")
                                val br by animateColorAsState(if (on) subBrOn else subBrOff, NfMotion.colorSpec(), label = "szb")
                                Column(
                                    Modifier.weight(1f).height(58.dp).pressable(0.95f) { vm.setSubScale(v) }
                                        .clip(RoundedCornerShape(14.dp)).background(bg)
                                        .border(1.dp, br, RoundedCornerShape(14.dp)),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                ) {
                                    Text("Аа", style = Type.Title.copy(fontSize = (13 + i * 2.5f).sp), color = if (on) Nf.Violet else Nf.Text)
                                    Text(pct, style = Type.Caption.copy(fontSize = 10.sp), color = if (on) Nf.Violet.copy(alpha = 0.85f) else Nf.TextMute)
                                }
                            }
                        }
                    }
                }
                item(key = "controls") {
                    Spacer(Modifier.height(12.dp))
                    Card {
                        SettingTitle("Перемотка", "Кнопки в плеере, двойной тап по краю экрана и наушники")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StepTile(5, Icons.Rounded.Replay5, "Точнее", seekStep) { vm.setSeekStep(it) }
                            StepTile(10, Icons.Rounded.Replay10, "Быстрее", seekStep) { vm.setSeekStep(it) }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text("Вид перемотки", style = Type.Label, color = Nf.TextDim)
                        Spacer(Modifier.height(8.dp))
                        SeekStylePicker(seekStyle, seekStep, vm::setSeekStyle)
                        Divider()
                        ToggleRow(
                            Icons.Rounded.FastForward, "Ускорение при удержании",
                            "Держите палец на видео — серия идёт в 2×", holdBoost,
                        ) { vm.setHoldBoost(it) }
                        Divider()
                        ToggleRow(
                            Icons.Rounded.Replay10, "Перемотка свайпом",
                            "Проведите по видео влево или вправо", swipeSeek,
                        ) { vm.setSwipeSeek(it) }
                        Divider()
                        ToggleRow(
                            Icons.Rounded.Tune, "Жесты яркости и громкости",
                            "Свайп вверх и вниз по левой и правой сторонам экрана", sideGestures,
                        ) { vm.setSideGestures(it) }
                        Divider()
                        ToggleRow(
                            Icons.Rounded.LightMode, "Запоминать яркость",
                            "Сохраняет яркость из свайпа в плеере между сериями", rememberBrightness,
                        ) { vm.setRememberBrightness(it) }
                        Divider()
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(Nf.Ink), contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.KeyboardDoubleArrowRight, null, tint = Nf.TextDim, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(
                                "В нижней панели плеера есть кнопка «+85» — быстрый пропуск опенинга",
                                style = Type.Caption, color = Nf.TextMute,
                            )
                        }
                    }
                }
                item(key = "smart") {
                    Spacer(Modifier.height(12.dp))
                    Card {
                        SettingTitle("Звук и заставки", "Дополнительные возможности плеера")
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                            ToggleRow(
                                Icons.Rounded.GraphicEq, "Нормализация громкости",
                                "Выравнивает тихие диалоги и громкие опенинги", normalizeAudio,
                            ) { vm.setNormalizeAudio(it) }
                            Divider()
                        }
                        ToggleRow(
                            Icons.Rounded.SkipNext, "Умный пропуск заставок (AniSkip)",
                            "Метки опенинга и эндинга по точному хронометражу серии. Если студия добавила своё интро — остаётся +85",
                            aniSkip,
                        ) { vm.setAniSkip(it) }
                        Divider()
                        ToggleRow(
                            Icons.Rounded.FastForward, "Автопереход к следующей серии",
                            "Запускает следующую серию через 7 секунд после окончания",
                            autoNext,
                        ) { vm.setAutoNext(it) }
                    }
                }
            }

            SettingsSection.Translation -> {
                item(key = "kind") {
                    Card {
                        SettingTitle("Как вы смотрите", "Что включать в новых тайтлах, пока вы не выбрали студию сами")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            KindTile("VoiceRu", Icons.Rounded.Mic, Nf.Pink, "Озвучка", kind) { vm.setKind(it) }
                            KindTile("SubRu", Icons.Rounded.ClosedCaption, Nf.Violet, "Субтитры", kind) { vm.setKind(it) }
                            KindTile("Raw", Icons.Rounded.Translate, Nf.Mint, "Оригинал", kind) { vm.setKind(it) }
                        }
                    }
                }
                item(key = "studios") {
                    Spacer(Modifier.height(12.dp))
                    Card {
                        SettingTitle(
                            "Любимые студии",
                            if (studios.isEmpty()) "Отмечайте студии звёздочкой ★ в списке переводов — на странице тайтла или в плеере"
                            else "Стоят первыми в списке переводов любого тайтла. Добавляются звёздочкой ★",
                        )
                        if (studios.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            studios.forEach { (key, name) -> StudioChip(key, name) { vm.removeStudio(key) } }
                        }
                    }
                    if (pickCount > 0) {
                        Spacer(Modifier.height(12.dp))
                        Card(padding = 6.dp) {
                            ActionRow(
                                Icons.Rounded.RestartAlt, "Выбор по тайтлам",
                                "Запомнено для $pickCount ${plural(pickCount, "тайтла", "тайтлов", "тайтлов")}",
                                "Сбросить", enabled = true, actionIcon = Icons.Rounded.RestartAlt,
                            ) { confirmPicks = true }
                        }
                    }
                }
            }

            SettingsSection.Alerts -> {
                item(key = "alerts") { AlertsSettings(signedIn = acc is AccountState.SignedIn) }
            }

            SettingsSection.Connection -> {
                item(key = "links") { AppLinksCard() }
                item(key = "mirrors") { Spacer(Modifier.height(12.dp)); MirrorsCard(vm) }
                if (acc is AccountState.SignedIn) {
                    item(key = "channels") { Spacer(Modifier.height(12.dp)); ChannelCard(vm) }
                }
                item(key = "h365-vault") {
                    val unlocked by vm.h365Unlocked.collectAsStateWithLifecycle()
                    if (unlocked) {
                        Spacer(Modifier.height(12.dp))
                        H365VaultCard(vm, onOpen = onOpenH365)
                    }
                }
            }

            SettingsSection.Data -> {
                item(key = "downloads") {
                    Card(padding = 6.dp) {
                        val n = downloads.items.size
                        val dlText = when {
                            downloads.runningCount > 0 -> "Скачивается: ${downloads.runningCount}" + if (n > 0) " · готово $n" else ""
                            n > 0 -> "$n ${plural(n, "серия", "серии", "серий")} · ${formatBytes(downloads.totalBytes)}"
                            else -> "Пусто · серии для офлайн-просмотра"
                        }
                        NavRow(
                            icon = Icons.Rounded.Download, tint = Nf.Mint, title = "Скачанные серии",
                            summary = dlText,
                            summaryColor = if (downloads.runningCount > 0) Nf.Violet else Nf.TextMute,
                            onClick = onDownloads,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Card {
                        SettingTitle(
                            "Качество загрузки",
                            if (downloadQuality == 0) "Сейчас берётся из настроек плеера (${quality}p)"
                            else "Скачивать серии в ${downloadQuality}p (или ближайшем ниже)",
                        )
                        Segmented(
                            options = listOf(0 to "Плеер", 1080 to "1080p", 720 to "720p", 480 to "480p"),
                            selected = downloadQuality,
                            onPick = { vm.setDownloadQuality(it) },
                        )
                        Divider()
                        ToggleRow(
                            Icons.Rounded.AutoDelete, "Удалять после просмотра",
                            "Освобождает память, когда скачанная серия досмотрена", autoDeleteWatched,
                        ) { vm.setAutoDeleteWatched(it) }
                        Divider()
                        ToggleRow(
                            Icons.Rounded.Wifi, "Скачивать только по Wi-Fi",
                            "На мобильной сети загрузки ставятся на паузу и докачиваются по Wi-Fi", wifiOnlyDownloads,
                        ) { vm.setWifiOnlyDownloads(it) }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                item(key = "data") {
                    Card(padding = 6.dp) {
                        ActionRow(
                            Icons.Rounded.History, "История просмотра",
                            history.distinctBy { it.animeId }.size.let { if (it == 0) "Пусто" else "$it ${plural(it, "тайтл", "тайтла", "тайтлов")}" },
                            "Очистить", enabled = history.isNotEmpty(),
                        ) { confirmHistory = true }
                        RowDivider()
                        ActionRow(
                            Icons.Rounded.Image, "Кэш обложек",
                            vm.cacheBytes?.let {
                                when {
                                    it == 0L -> "Пусто"
                                    it < 1L shl 20 -> "Меньше 1 МБ"
                                    else -> "${it / (1L shl 20)} МБ"
                                }
                            } ?: "…",
                            "Очистить", enabled = (vm.cacheBytes ?: 0) > 0,
                        ) { vm.clearCache(ctx) }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                item(key = "backup") {
                    Card {
                        SettingTitle(
                            "Резервная копия",
                            "Сохраняет любимые студии, привязки переводов, зеркала и настройки плеера. Аккаунт и cookies не попадают в файл",
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                Modifier
                                    .weight(1f)
                                    .pressable(0.95f) { exportLauncher.launch("neifur365-backup-${java.time.LocalDate.now()}.json") }
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Nf.Violet.copy(alpha = 0.14f))
                                    .border(1.dp, Nf.Violet.copy(alpha = 0.38f), RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 13.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.UploadFile, null, tint = Nf.Violet, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(7.dp))
                                Text("Экспорт", style = Type.Label, color = Nf.Text, maxLines = 1)
                            }
                            Row(
                                Modifier
                                    .weight(1f)
                                    .pressable(0.95f) { importLauncher.launch(arrayOf("application/json", "*/*")) }
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Nf.SurfaceHi)
                                    .border(1.dp, Nf.Line, RoundedCornerShape(16.dp))
                                    .padding(horizontal = 14.dp, vertical = 13.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.FileOpen, null, tint = Nf.TextDim, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(7.dp))
                                Text("Импорт", style = Type.Label, color = Nf.Text, maxLines = 1)
                            }
                        }
                    }
                }
            }

            SettingsSection.Appearance -> {
                item(key = "appearance") {
                    AppearanceSection(
                        appearance = appearance,
                        activeIcon = activeIcon,
                        winterEnabled = winterEnabled,
                        winterOverride = labs.winterOverride,
                        onToggleWinter = vm::setWinterEnabled,
                        onUpdate = vm::updateAppearance,
                        onOpenIcons = { onOpenSection(SettingsSection.AppIcon) },
                        onReset = {
                            vm.resetAppearance()
                            vm.notice = SettingsNotice("Оформление сброшено")
                        },
                    )
                }
            }

            SettingsSection.AppIcon -> {
                item(key = "app_icon") {
                    AppIconSection(
                        active = activeIcon,
                        onPick = { picked ->
                            if (picked != activeIcon) {
                                if (AppIconManager.apply(ctx, picked)) {
                                    activeIcon = picked
                                    vm.notice = SettingsNotice("Иконка «${picked.title}» применена")
                                } else {
                                    vm.notice = SettingsNotice("Не удалось сменить иконку", isError = true)
                                }
                            }
                        },
                    )
                }
            }

            SettingsSection.Support -> {
                item(key = "support") {
                    SupportSection(onCopied = { vm.notice = SettingsNotice("Ссылка скопирована") })
                }
            }

            SettingsSection.About -> {
                item(key = "about") {
                    AboutSection(
                        vm = vm,
                        onOpenSupport = { onOpenSection(SettingsSection.Support) },
                    )
                }
            }

            SettingsSection.Debug -> {
                item(key = "debug") {
                    DebugSection(
                        vm = vm,
                        activeIcon = activeIcon,
                        onOpenLabs = { onOpenSection(SettingsSection.Labs) },
                        onWelcome = {
                            vm.showWelcome()
                            onBack()
                        },
                        onNotice = { msg, err -> vm.notice = SettingsNotice(msg, err) },
                    )
                }
            }

            SettingsSection.Labs -> {
                item(key = "labs") {
                    LabsSection(
                        vm = vm,
                        onOpenDemoWrapped = { onOpenWrapped(true) },
                        onShowNewYear = onShowNewYear,
                        onNotice = { msg, err -> vm.notice = SettingsNotice(msg, err) },
                    )
                }
            }
        }
        }
        }

        NfToast(
            message = vm.notice?.text,
            isError = vm.notice?.isError == true,
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp).padding(bottom = navBarBottomPadding(16.dp)),
        )
    }

    if (confirmHistory) NfDialog(
        title = "Очистить историю?",
        message = "Пропадут «Продолжить просмотр» и позиции в сериях на этом телефоне. Списки на Anime 365 не изменятся.",
        confirmText = "Очистить",
        destructive = true,
        onConfirm = { vm.clearHistory(); confirmHistory = false },
        onDismiss = { confirmHistory = false },
    )
    if (confirmPicks) NfDialog(
        title = "Сбросить выбор студий?",
        message = "Тайтлы снова будут включаться по настройке «Как вы смотрите», любимые студии останутся.",
        confirmText = "Сбросить",
        destructive = true,
        onConfirm = { vm.clearPicks(); confirmPicks = false },
        onDismiss = { confirmPicks = false },
    )
}

@Composable
private fun AppearanceSection(
    appearance: AppearanceSettings,
    activeIcon: AppIcon,
    winterEnabled: Boolean,
    winterOverride: WinterOverride,
    onToggleWinter: (Boolean) -> Unit,
    onUpdate: ((AppearanceSettings) -> AppearanceSettings) -> Unit,
    onOpenIcons: () -> Unit,
    onReset: () -> Unit,
) {
    val haptics = rememberNfHaptics()
    val winterActive = LocalWinterActive.current
    val today = LocalTodayDate.current
    val wrappedYear = remember(today) { wrappedTargetYear(today) }
    val showWinterToggle = WinterEvent.ACTIVE && (isInWinterWindow(today) || winterOverride != WinterOverride.Auto)
    val accents = remember(winterActive, appearance.accent) {
        AccentPreset.entries.filter { preset ->
            val okSystem = preset != AccentPreset.System || Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            val okSeasonal = !preset.seasonal || winterActive || preset == appearance.accent
            okSystem && okSeasonal
        }
    }
    Column(Modifier.fillMaxWidth()) {
        // 1. Live miniature app preview reacting immediately to every preference change
        AppearanceLivePreview(appearance, winterPreview = winterActive)

        if (showWinterToggle) {
            Spacer(Modifier.height(12.dp))
            Card {
                ToggleRow(
                    icon = Icons.Rounded.AcUnit,
                    title = "Новогоднее оформление",
                    hint = if (winterOverride != WinterOverride.Auto) {
                        "Сейчас зафиксировано в Labs (${winterOverride.title})"
                    } else {
                        "Лёгкий снег, зимний декор и\u00A0Итоги\u00A0$wrappedYear"
                    },
                    checked = winterEnabled,
                ) { on ->
                    haptics.tick()
                    onToggleWinter(on)
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // 2. Surface & Accent palette
        Card {
            SettingTitle("Тема и акцент", "Глубина тёмного фона и основной цвет интерфейса")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeSurface.entries.forEach { surface ->
                    SurfaceTile(
                        surface = surface,
                        dynamicSurface = appearance.dynamicSurface,
                        selected = appearance.surface == surface,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (appearance.surface != surface) {
                                haptics.tick()
                                onUpdate { it.copy(surface = surface) }
                            }
                        },
                    )
                }
            }

            AnimatedVisibility(
                visible = appearance.surface == ThemeSurface.Graphite && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
                enter = expandVertically(NfMotion.sizeSpec()) + fadeIn(NfMotion.quickSpec()),
                exit = shrinkVertically(NfMotion.sizeSpec()) + fadeOut(NfMotion.quickSpec()),
            ) {
                Box(
                    Modifier
                        .padding(top = 10.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Nf.Ink.copy(alpha = 0.6f))
                        .border(1.dp, Nf.Line, RoundedCornerShape(16.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    ToggleRow(
                        Icons.Rounded.Palette,
                        "Системный фон (Material You)",
                        "Подстраивает тёмный фон и карточки под цвета обоев",
                        appearance.dynamicSurface,
                    ) { on ->
                        haptics.tick()
                        onUpdate { it.copy(dynamicSurface = on) }
                    }
                }
            }

            Divider()

            val cols = if (accents.size > 6) 4 else 3
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                accents.chunked(cols).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEach { preset ->
                            AccentSwatch(
                                preset = preset,
                                selected = appearance.accent == preset,
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    if (appearance.accent != preset) {
                                        haptics.tick()
                                        onUpdate { it.copy(accent = preset) }
                                    }
                                },
                            )
                        }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            Divider()

            ToggleRow(
                Icons.Rounded.AutoAwesome,
                "Цвет обложки на странице тайтла",
                "Подстраивает кнопки и теги под палитру постера аниме",
                appearance.dynamicDetailAccent,
            ) { on ->
                haptics.tick()
                onUpdate { it.copy(dynamicDetailAccent = on) }
            }
        }

        Spacer(Modifier.height(12.dp))

        // 3. Home Hero Style
        Card {
            SettingTitle("Главный экран", "Внешний вид верхней секции с главными онгоингами")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HomeHeroStyle.entries.forEach { style ->
                    HeroStyleTile(
                        style = style,
                        selected = appearance.homeHero == style,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (appearance.homeHero != style) {
                                haptics.tick()
                                onUpdate { it.copy(homeHero = style) }
                            }
                        },
                    )
                }
            }
            Text(
                "В режиме «Без баннера» все главные онгоинги остаются в ряду «Сейчас выходит»",
                style = Type.Caption,
                color = Nf.TextMute,
                modifier = Modifier.padding(top = 12.dp),
            )
        }

        Spacer(Modifier.height(12.dp))

        // 4. Navigation & Cards
        Card {
            SettingTitle("Навигация и карточки", "Панель вкладок, плотность сетки и отображение обложек")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NavBarStyle.entries.forEach { bar ->
                    NavBarStyleTile(
                        style = bar,
                        selected = appearance.navBar == bar,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            if (appearance.navBar != bar) {
                                haptics.tick()
                                onUpdate { it.copy(navBar = bar) }
                            }
                        },
                    )
                }
            }

            Divider()

            SettingTitle("Сетка обложек", "Количество колонок в Каталоге и Списках")
            Segmented(
                options = GridDensity.entries.map { it to it.title },
                selected = appearance.gridDensity,
                onPick = { picked ->
                    if (appearance.gridDensity != picked) {
                        haptics.tick()
                        onUpdate { it.copy(gridDensity = picked) }
                    }
                },
            )

            Divider()

            SettingTitle("Вид вкладки «Списки»", "Как показывать тайтлы в разделах списков")
            Segmented(
                options = LibraryLayout.entries.map { it to it.title },
                selected = appearance.libraryLayout,
                onPick = { picked ->
                    if (appearance.libraryLayout != picked) {
                        haptics.tick()
                        onUpdate { it.copy(libraryLayout = picked) }
                    }
                },
            )

            Divider()

            SettingTitle("Углы обложек", "Скругление постеров во всём приложении")
            Segmented(
                options = PosterCorners.entries.map { it to it.title },
                selected = appearance.posterCorners,
                onPick = { picked ->
                    if (appearance.posterCorners != picked) {
                        haptics.tick()
                        onUpdate { it.copy(posterCorners = picked) }
                    }
                },
            )

            Divider()

            ToggleRow(
                Icons.Rounded.Image,
                "Рейтинг на обложках",
                "Показывать звёздочку с оценкой поверх постеров",
                appearance.showPosterScore,
            ) { on ->
                haptics.tick()
                onUpdate { it.copy(showPosterScore = on) }
            }
        }

        Spacer(Modifier.height(12.dp))

        // 5. App Icon Entry
        Card(padding = 6.dp) {
            NavRow(
                icon = Icons.Rounded.Image,
                tint = Nf.Violet,
                title = SettingsSection.AppIcon.title,
                summary = activeIcon.title,
                leading = {
                    AdaptiveIconPreview(
                        icon = activeIcon,
                        size = 40.dp,
                        shape = RoundedCornerShape(13.dp),
                        borderAlpha = 0.22f,
                    )
                },
            ) {
                haptics.tick()
                onOpenIcons()
            }
        }

        // 6. Reset Appearance
        AnimatedVisibility(
            visible = appearance != AppearanceSettings(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            val padH = rememberScreenLayout().horizontalPadding
            Box(
                Modifier
                    .padding(horizontal = padH)
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Nf.Surface)
                    .border(1.dp, Nf.Line, RoundedCornerShape(18.dp))
                    .pressable(0.97f) {
                        haptics.tick()
                        onReset()
                    }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.RestartAlt, null, tint = Nf.TextDim, modifier = Modifier.size(18.dp))
                    Text("Сбросить оформление", style = Type.Label, color = Nf.TextDim)
                }
            }
        }
    }
}

private val PreviewSnowflakes = listOf(
    0.11f to 0.16f, 0.24f to 0.42f, 0.37f to 0.12f, 0.52f to 0.28f,
    0.68f to 0.15f, 0.83f to 0.34f, 0.91f to 0.62f, 0.17f to 0.78f,
    0.44f to 0.86f, 0.74f to 0.82f, 0.61f to 0.54f, 0.29f to 0.64f,
)

@Composable
private fun AppearanceLivePreview(
    appearance: AppearanceSettings,
    winterPreview: Boolean = false,
) {
    val palette = LocalNfColors.current
    val accent = Nf.Violet
    val accentEnd = Nf.AccentEnd
    val frameShape = RoundedCornerShape(22.dp)
    Card {
        Box(
            Modifier.fillMaxWidth()
                .clip(frameShape)
                .background(palette.ink)
                .border(1.dp, palette.line, frameShape)
                .drawBehind {
                    if (winterPreview) {
                        PreviewSnowflakes.forEachIndexed { idx, (fx, fy) ->
                            val r = (1.1f + (idx % 3) * 0.55f).dp.toPx()
                            val a = 0.10f + (idx % 4) * 0.045f
                            drawCircle(
                                color = palette.text.copy(alpha = a),
                                radius = r,
                                center = Offset(size.width * fx, size.height * fy),
                            )
                        }
                    }
                }
                .padding(14.dp),
        ) {
            Column(Modifier.fillMaxWidth()) {
                // Mini top bar
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box {
                        Text("neifur", style = Type.Title.copy(fontSize = 13.5.sp), color = palette.text)
                        if (winterPreview) {
                            WinterWordmarkHat(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .offset(x = (-3).dp, y = (-5).dp)
                                    .graphicsLayer { scaleX = 0.62f; scaleY = 0.62f },
                                big = false,
                            )
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "365",
                        style = Type.Caption.copy(fontSize = 9.5.sp),
                        color = palette.ink,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Brush.linearGradient(listOf(accent, accentEnd)))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.size(18.dp).clip(CircleShape).background(palette.surface).border(1.dp, palette.line, CircleShape))
                    Spacer(Modifier.width(5.dp))
                    Box(Modifier.size(18.dp).clip(CircleShape).background(palette.surface).border(1.dp, palette.line, CircleShape))
                }
                Spacer(Modifier.height(10.dp))

                // Mini hero preview matching selected HomeHeroStyle
                AnimatedContent(
                    targetState = appearance.homeHero,
                    transitionSpec = { (fadeIn(tween(200)) + expandVertically()) togetherWith (fadeOut(tween(150)) + shrinkVertically()) },
                    label = "preview-hero",
                ) { hero ->
                    when (hero) {
                        HomeHeroStyle.Poster -> Column(Modifier.padding(bottom = 10.dp)) {
                            Box(
                                Modifier.fillMaxWidth().height(84.dp).clip(RoundedCornerShape(14.dp))
                                    .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.28f), palette.surfaceHi)))
                                    .border(1.dp, palette.line, RoundedCornerShape(14.dp))
                                    .padding(10.dp),
                            ) {
                                Column(Modifier.align(Alignment.BottomStart)) {
                                    Box(Modifier.width(56.dp).height(6.dp).clip(CircleShape).background(palette.text.copy(alpha = 0.85f)))
                                    Spacer(Modifier.height(5.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Box(Modifier.width(34.dp).height(12.dp).clip(CircleShape).background(palette.text))
                                        Box(Modifier.width(18.dp).height(4.dp).clip(CircleShape).background(accent))
                                    }
                                }
                            }
                        }
                        HomeHeroStyle.Showcase -> Column(Modifier.padding(bottom = 10.dp)) {
                            Row(
                                Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(14.dp))
                                    .background(Brush.horizontalGradient(listOf(accent.copy(alpha = 0.22f), palette.surface)))
                                    .border(1.dp, palette.line, RoundedCornerShape(14.dp))
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier.width(36.dp).fillMaxHeight().clip(RoundedCornerShape(8.dp))
                                        .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.5f), accentEnd.copy(alpha = 0.35f))))
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    Box(Modifier.fillMaxWidth(0.7f).height(6.dp).clip(CircleShape).background(palette.text.copy(alpha = 0.85f)))
                                    Box(Modifier.fillMaxWidth(0.42f).height(4.dp).clip(CircleShape).background(palette.textMute))
                                    Box(Modifier.width(38.dp).height(12.dp).clip(CircleShape).background(palette.text))
                                }
                            }
                        }
                        HomeHeroStyle.None -> Spacer(Modifier.height(2.dp))
                    }
                }

                // Mini continue card + progress bar
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.surface)
                        .border(1.dp, palette.line.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                        .padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(width = 24.dp, height = 34.dp).clip(RoundedCornerShape(6.dp)).background(palette.surfaceHi))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Box(Modifier.fillMaxWidth(0.58f).height(6.dp).clip(CircleShape).background(palette.text.copy(alpha = 0.85f)))
                        Spacer(Modifier.height(5.dp))
                        Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(palette.line)) {
                            Box(Modifier.fillMaxWidth(0.62f).fillMaxHeight().clip(CircleShape).background(accent))
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.size(20.dp).clip(CircleShape).background(palette.surfaceHi),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = palette.text, modifier = Modifier.size(12.dp))
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Mini poster grid row reflecting gridDensity, posterCorners and showPosterScore
                val previewCols = if (appearance.gridDensity == GridDensity.Large) 2 else 3
                val miniRadius = when (appearance.posterCorners) {
                    PosterCorners.Soft -> 7.dp
                    PosterCorners.Medium -> 5.dp
                    PosterCorners.Sharp -> 2.5.dp
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(previewCols) {
                        Box(
                            Modifier.weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(miniRadius))
                                .background(palette.surfaceHi)
                                .border(1.dp, palette.line.copy(alpha = 0.7f), RoundedCornerShape(miniRadius))
                                .padding(3.dp),
                        ) {
                            if (appearance.showPosterScore) {
                                Box(
                                    Modifier.width(12.dp).height(5.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Nf.Amber.copy(alpha = 0.85f))
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Mini bottom navigation bar matching NavBarStyle
                AnimatedContent(
                    targetState = appearance.navBar,
                    transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) },
                    label = "preview-nav",
                ) { bar ->
                    when (bar) {
                        NavBarStyle.Floating -> Row(
                            Modifier.fillMaxWidth().height(26.dp).clip(CircleShape)
                                .background(palette.glass).border(1.dp, palette.glassBorder, CircleShape).padding(3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.weight(1.8f).fillMaxHeight().clip(CircleShape).background(accent.copy(alpha = 0.24f)))
                            repeat(3) {
                                Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                                    Box(Modifier.size(6.dp).clip(CircleShape).background(palette.textMute.copy(alpha = 0.55f)))
                                }
                            }
                        }
                        NavBarStyle.Classic -> Row(
                            Modifier.fillMaxWidth().height(26.dp).clip(RoundedCornerShape(8.dp))
                                .background(palette.surface).border(1.dp, palette.line.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Box(Modifier.width(24.dp).height(11.dp).clip(CircleShape).background(accent.copy(alpha = 0.26f)))
                            repeat(3) {
                                Box(Modifier.width(12.dp).height(6.dp).clip(CircleShape).background(palette.textMute.copy(alpha = 0.45f)))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SurfaceTile(
    surface: ThemeSurface,
    dynamicSurface: Boolean,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val ctx = LocalContext.current
    val dyn = if (surface == ThemeSurface.Graphite && dynamicSurface && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        androidx.compose.material3.dynamicDarkColorScheme(ctx)
    } else null
    val preview = remember(surface, dynamicSurface, dyn) {
        resolvePalette(
            surface = surface,
            accent = AccentPreset.Violet,
            dynamicSurface = dynamicSurface,
            systemBg = dyn?.background,
            systemSurface = dyn?.surfaceContainer,
            systemSurfaceHi = dyn?.surfaceContainerHigh,
            systemOutline = dyn?.outlineVariant,
        )
    }
    val progress by animateFloatAsState(if (selected) 1f else 0f, NfMotion.quickSpec(), label = "sf-sel")
    val bg = lerp(Nf.Ink.compositeOver(Nf.Surface), Nf.Violet.copy(alpha = 0.16f).compositeOver(Nf.Surface), progress)
    val br = lerp(Nf.Line.compositeOver(Nf.Surface), Nf.Violet.copy(alpha = 0.62f).compositeOver(Nf.Surface), progress)
    val labelColor = lerp(Nf.TextDim, Nf.Text, progress)
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(bg).border(1.dp, br, RoundedCornerShape(16.dp))
            .pressable(0.95f, onClick = onClick).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(10.dp))
                .background(preview.ink).border(1.dp, preview.line, RoundedCornerShape(10.dp))
                .padding(5.dp),
        ) {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(preview.surface))
                Box(Modifier.width(14.dp).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(preview.surfaceHi))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(surface.title, style = Type.Label, color = labelColor, maxLines = 1)
    }
}

@Composable
private fun AccentSwatch(preset: AccentPreset, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val (p, s) = if (preset == AccentPreset.System && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val dyn = androidx.compose.material3.dynamicDarkColorScheme(ctx)
        normalizeDarkAccent(dyn.primary) to normalizeDarkAccent(dyn.tertiary)
    } else {
        preset.primary to preset.secondary
    }
    val progress by animateFloatAsState(if (selected) 1f else 0f, NfMotion.quickSpec(), label = "ac-sel")
    val ringColor = lerp(Nf.Line, p, progress)
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).pressable(0.92f, onClick = onClick).padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Box(
                Modifier.size(42.dp).clip(CircleShape)
                    .border(if (selected) 2.dp else 1.dp, ringColor, CircleShape)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(p, s))),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(Icons.Rounded.Check, null, tint = Nf.Ink, modifier = Modifier.size(16.dp))
                }
            }
            if (preset.seasonal) {
                Box(
                    Modifier
                        .offset(x = 2.dp, y = (-2).dp)
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(Nf.Surface)
                        .border(1.dp, p.copy(alpha = 0.7f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.AcUnit, null, tint = p, modifier = Modifier.size(10.dp))
                }
            }
        }
        Spacer(Modifier.height(5.dp))
        Text(
            preset.title,
            style = Type.Caption.copy(fontSize = 11.sp),
            color = if (selected) Nf.Text else Nf.TextMute,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HeroStyleTile(style: HomeHeroStyle, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val progress by animateFloatAsState(if (selected) 1f else 0f, NfMotion.quickSpec(), label = "hs-sel")
    val bg = lerp(Nf.Ink.compositeOver(Nf.Surface), Nf.Violet.copy(alpha = 0.16f).compositeOver(Nf.Surface), progress)
    val br = lerp(Nf.Line.compositeOver(Nf.Surface), Nf.Violet.copy(alpha = 0.62f).compositeOver(Nf.Surface), progress)
    val labelColor = lerp(Nf.TextDim, Nf.Text, progress)
    val accent = Nf.Violet
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(bg).border(1.dp, br, RoundedCornerShape(16.dp))
            .pressable(0.95f, onClick = onClick).padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Wireframe mini screen
        Column(
            Modifier.width(44.dp).height(58.dp).clip(RoundedCornerShape(9.dp))
                .background(Nf.Ink).border(1.dp, Nf.Line, RoundedCornerShape(9.dp)).padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            when (style) {
                HomeHeroStyle.Poster -> {
                    Box(Modifier.fillMaxWidth().height(32.dp).clip(RoundedCornerShape(5.dp)).background(accent.copy(alpha = 0.35f)))
                    Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(4.dp)).background(Nf.SurfaceHi))
                }
                HomeHeroStyle.Showcase -> {
                    Box(Modifier.fillMaxWidth(0.55f).height(4.dp).clip(CircleShape).background(Nf.TextMute))
                    Row(
                        Modifier.fillMaxWidth().height(20.dp).clip(RoundedCornerShape(5.dp)).background(Nf.SurfaceHi).padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(10.dp).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(accent.copy(alpha = 0.55f)))
                        Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(Nf.TextDim))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(3) { Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(3.dp)).background(Nf.SurfaceHi)) }
                    }
                }
                HomeHeroStyle.None -> {
                    Box(Modifier.fillMaxWidth(0.55f).height(4.dp).clip(CircleShape).background(Nf.TextMute))
                    Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(4.dp)).background(accent.copy(alpha = 0.25f)))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(3) { Box(Modifier.weight(1f).height(22.dp).clip(RoundedCornerShape(3.dp)).background(Nf.SurfaceHi)) }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(style.title, style = Type.Label.copy(fontSize = 12.sp), color = labelColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun NavBarStyleTile(style: NavBarStyle, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val progress by animateFloatAsState(if (selected) 1f else 0f, NfMotion.quickSpec(), label = "nb-sel")
    val bg = lerp(Nf.Ink.compositeOver(Nf.Surface), Nf.Violet.copy(alpha = 0.16f).compositeOver(Nf.Surface), progress)
    val br = lerp(Nf.Line.compositeOver(Nf.Surface), Nf.Violet.copy(alpha = 0.62f).compositeOver(Nf.Surface), progress)
    val labelColor = lerp(Nf.TextDim, Nf.Text, progress)
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(bg).border(1.dp, br, RoundedCornerShape(16.dp))
            .pressable(0.95f, onClick = onClick).padding(12.dp),
    ) {
        Box(
            Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(10.dp))
                .background(Nf.Ink).border(1.dp, Nf.Line, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            when (style) {
                NavBarStyle.Floating -> Row(
                    Modifier.padding(horizontal = 8.dp, vertical = 5.dp).fillMaxWidth().height(14.dp)
                        .clip(CircleShape).background(Nf.SurfaceHi).border(1.dp, Nf.Line, CircleShape).padding(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1.6f).fillMaxHeight().clip(CircleShape).background(Nf.Violet.copy(alpha = 0.45f)))
                    repeat(3) { Box(Modifier.weight(1f)) }
                }
                NavBarStyle.Classic -> Row(
                    Modifier.fillMaxWidth().height(14.dp).background(Nf.SurfaceHi).padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(Modifier.width(14.dp).height(6.dp).clip(CircleShape).background(Nf.Violet.copy(alpha = 0.55f)))
                    repeat(3) { Box(Modifier.width(8.dp).height(4.dp).clip(CircleShape).background(Nf.TextMute)) }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(style.title, style = Type.Label, color = labelColor)
        Text(style.subtitle, style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(top = 1.dp))
    }
}

private enum class IconPreviewShape(val label: String, val shape: Shape) {
    Squircle("Сквиркл", RoundedCornerShape(percent = 28)),
    Circle("Круг", CircleShape),
    Square("Квадрат", RoundedCornerShape(percent = 18)),
}

/** Mimics Android's 72dp/108dp adaptive icon viewport crop across launcher mask shapes. */
@Composable
private fun AdaptiveIconPreview(
    icon: AppIcon,
    size: Dp,
    shape: Shape,
    modifier: Modifier = Modifier,
    borderAlpha: Float = 0.12f,
) {
    Box(modifier.size(size).clip(shape).background(Nf.Ink)) {
        Image(
            painter = painterResource(icon.bgRes),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f },
        )
        Image(
            painter = painterResource(icon.fgRes),
            contentDescription = icon.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize().graphicsLayer { scaleX = 1.5f; scaleY = 1.5f },
        )
        Box(Modifier.matchParentSize().border(1.dp, Color.White.copy(alpha = borderAlpha), shape))
    }
}

@Composable
private fun AppIconSection(active: AppIcon, onPick: (AppIcon) -> Unit) {
    val haptics = rememberNfHaptics()
    val padH = rememberScreenLayout().horizontalPadding
    var previewShape by remember { mutableStateOf(IconPreviewShape.Squircle) }

    Column(Modifier.fillMaxWidth()) {
        Card {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Nf.Violet.copy(alpha = 0.18f),
                                Nf.AccentEnd.copy(alpha = 0.08f),
                                Nf.Ink,
                            ),
                        ),
                    )
                    .border(1.dp, Nf.Line, RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 22.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AnimatedContent(
                        targetState = active,
                        transitionSpec = {
                            (fadeIn(tween(220)) + scaleIn(tween(240, easing = NfMotion.EaseEmphasized), initialScale = 0.9f)) togetherWith
                                (fadeOut(tween(150)) + scaleOut(tween(180), targetScale = 0.94f))
                        },
                        label = "icon-showcase",
                    ) { shown ->
                        AdaptiveIconPreview(
                            icon = shown,
                            size = 84.dp,
                            shape = previewShape.shape,
                            borderAlpha = 0.18f,
                        )
                    }
                    Text(
                        "Neifur 365",
                        style = Type.Caption.copy(fontSize = 11.5.sp),
                        color = Nf.Text,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    Text(
                        active.title,
                        style = Type.Title.copy(fontSize = 17.sp),
                        color = Nf.Text,
                        modifier = Modifier.padding(top = 14.dp),
                    )
                    Text(
                        active.tagline,
                        style = Type.Caption,
                        color = Nf.TextMute,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            Segmented(
                options = IconPreviewShape.entries.map { it to it.label },
                selected = previewShape,
                onPick = {
                    if (it != previewShape) {
                        haptics.tick()
                        previewShape = it
                    }
                },
            )
        }

        Spacer(Modifier.height(12.dp))

        Card {
            SettingTitle("Коллекция иконок", "Все варианты адаптивные и поддерживают тематические значки Android")
            AppIcon.entries.chunked(3).forEachIndexed { rowIdx, row ->
                if (rowIdx > 0) Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { icon ->
                        val selected = icon == active
                        val bg by animateColorAsState(
                            if (selected) Nf.Violet.copy(alpha = 0.14f).compositeOver(Nf.Ink) else Nf.Ink,
                            NfMotion.colorSpec(),
                            label = "icon-tile-bg",
                        )
                        val br by animateColorAsState(
                            if (selected) Nf.Violet.copy(alpha = 0.72f) else Nf.Line,
                            NfMotion.colorSpec(),
                            label = "icon-tile-br",
                        )
                        val badgeScale by animateFloatAsState(
                            if (selected) 1f else 0f,
                            NfMotion.SpringSnappy,
                            label = "icon-tile-check",
                        )
                        Column(
                            Modifier.weight(1f)
                                .clip(RoundedCornerShape(18.dp))
                                .background(bg)
                                .border(1.dp, br, RoundedCornerShape(18.dp))
                                .pressable(0.94f) {
                                    haptics.tick()
                                    onPick(icon)
                                }
                                .padding(top = 12.dp, bottom = 10.dp, start = 6.dp, end = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(Modifier.padding(2.dp), contentAlignment = Alignment.TopEnd) {
                                AdaptiveIconPreview(
                                    icon = icon,
                                    size = 58.dp,
                                    shape = previewShape.shape,
                                    borderAlpha = if (selected) 0.22f else 0.12f,
                                )
                                if (badgeScale > 0.01f) {
                                    Box(
                                        Modifier.offset(x = 4.dp, y = (-4).dp)
                                            .size(20.dp)
                                            .graphicsLayer {
                                                scaleX = badgeScale
                                                scaleY = badgeScale
                                                alpha = badgeScale.coerceIn(0f, 1f)
                                            }
                                            .clip(CircleShape)
                                            .background(Nf.Violet)
                                            .border(1.5.dp, Nf.Ink, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Check, null, tint = Nf.Ink, modifier = Modifier.size(12.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                icon.shortTitle,
                                style = Type.Caption.copy(fontSize = 11.5.sp),
                                color = if (selected) Nf.Text else Nf.TextDim,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        Text(
            "Рабочий стол обновит иконку через 1–3 секунды. На некоторых оболочках ярлык может переместиться на свободное место.",
            style = Type.Caption,
            color = Nf.TextMute,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = padH + 8.dp, vertical = 14.dp),
        )
    }
}

private enum class DebugLogFilter(val label: String) {
    All("Все"),
    Issues("Ошибки"),
}

@Composable
private fun DebugSection(
    vm: SettingsVm,
    activeIcon: AppIcon,
    onOpenLabs: () -> Unit,
    onWelcome: () -> Unit,
    onNotice: (String, Boolean) -> Unit,
) {
    val ctx = LocalContext.current
    val haptics = rememberNfHaptics()
    val padH = rememberScreenLayout().horizontalPadding
    val events by DebugLog.events.collectAsStateWithLifecycle()
    val lastCrash by DebugLog.lastCrash.collectAsStateWithLifecycle()
    val online by vm.online.collectAsStateWithLifecycle()
    val channel by vm.channel.collectAsStateWithLifecycle()
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val labs by vm.labs.collectAsStateWithLifecycle()

    var filter by remember { mutableStateOf(DebugLogFilter.All) }
    var showAllEvents by remember { mutableStateOf(false) }
    var expandCrash by remember { mutableStateOf(false) }

    val activeMirror = vm.mirrors?.firstOrNull { it.active }?.host
        ?: vm.base?.removePrefix("https://")
        ?: "Авто"
    val activeChannel = channel.setup?.let { s -> s.channels.firstOrNull { it.id == s.current }?.label }
        ?: "Не загружен"
    val deviceName = remember {
        listOf(Build.MANUFACTURER, Build.MODEL)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")
            .ifBlank { "Android" }
    }
    val summary = remember(activeMirror, activeChannel, activeIcon, online, vm.cacheBytes, downloads.totalBytes, labs) {
        DebugSummary(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            buildType = if (BuildConfig.DEBUG) "debug" else "release",
            device = deviceName,
            androidVersion = Build.VERSION.RELEASE ?: "?",
            apiLevel = Build.VERSION.SDK_INT,
            mirror = activeMirror,
            channel = activeChannel,
            iconTitle = "${activeIcon.title} (${activeIcon.id})",
            online = online,
            cacheSize = vm.cacheBytes?.let(::formatBytes) ?: "—",
            downloadsSize = formatBytes(downloads.totalBytes),
            labs = labsSummary(labs),
        )
    }

    val filtered = remember(events, filter) {
        val base = when (filter) {
            DebugLogFilter.All -> events
            DebugLogFilter.Issues -> events.filter { it.level != DebugLevel.Info }
        }
        base.asReversed()
    }
    val visibleEvents = if (showAllEvents) filtered else filtered.take(25)

    fun copyReport() {
        val text = buildDebugReport(summary, lastCrash, events)
        ctx.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("Neifur 365 Debug Report", text))
        onNotice("Отчёт скопирован", false)
    }

    fun shareReport() {
        runCatching {
            val text = buildDebugReport(summary, lastCrash, events)
            val file = DebugLog.writeReportFile(ctx, text)
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Neifur 365 ${BuildConfig.VERSION_NAME} Debug Report")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(send, "Отправить отчёт"))
        }.onFailure {
            onNotice("Не удалось экспортировать отчёт", true)
        }
    }

    Column(Modifier.fillMaxWidth()) {
        // Warning banner clearly marking this area for developers and QA testers.
        Column(
            Modifier.padding(horizontal = padH).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(Nf.Amber.copy(alpha = 0.16f), Nf.Violet.copy(alpha = 0.08f), Nf.Surface)))
                .border(1.dp, Nf.Amber.copy(alpha = 0.34f), RoundedCornerShape(24.dp))
                .padding(20.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                        .background(Nf.Amber.copy(alpha = 0.18f))
                        .border(1.dp, Nf.Amber.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.WarningAmber, null, tint = Nf.Amber, modifier = Modifier.size(23.dp))
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "DEBUG",
                    style = Type.Overline.copy(fontSize = 10.5.sp),
                    color = Nf.Amber,
                    modifier = Modifier.clip(CircleShape)
                        .background(Nf.Amber.copy(alpha = 0.15f))
                        .border(1.dp, Nf.Amber.copy(alpha = 0.32f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            Text(
                "Служебное меню",
                style = Type.Title.copy(fontSize = 16.5.sp),
                color = Nf.Text,
                modifier = Modifier.padding(top = 14.dp),
            )
            Text(
                "Раздел для тестирования приложения и сбора логов. Если вы попали сюда случайно и не знаете, зачем эти инструменты — просто вернитесь назад и ничего не нажимайте. Логи хранятся только на устройстве и автоматически очищаются от токенов и личных данных.",
                style = Type.Caption,
                color = Nf.TextDim,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        if (lastCrash != null) {
            val crash = lastCrash!!
            Spacer(Modifier.height(12.dp))
            Column(
                Modifier.padding(horizontal = padH).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Nf.Red.copy(alpha = 0.16f), Nf.Surface)))
                    .border(1.dp, Nf.Red.copy(alpha = 0.36f), RoundedCornerShape(24.dp))
                    .padding(18.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Nf.Red.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.BugReport, null, tint = Nf.Red, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Последний сбой", style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text)
                        Text(formatDebugTime(crash.timeMs, withDate = true), style = Type.Caption, color = Nf.Red.copy(alpha = 0.9f))
                    }
                    Row(
                        Modifier.clip(CircleShape)
                            .background(Nf.Ink.copy(alpha = 0.7f))
                            .border(1.dp, Nf.Red.copy(alpha = 0.32f), CircleShape)
                            .pressable(0.94f) {
                                haptics.tick()
                                val text = "${formatDebugTime(crash.timeMs, withDate = true)}\n${crash.summary}\n${crash.trace}"
                                ctx.getSystemService(ClipboardManager::class.java)
                                    ?.setPrimaryClip(ClipData.newPlainText("Crash Trace", text))
                                onNotice("Стек сбоя скопирован", false)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, tint = Nf.TextDim, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Стек", style = Type.Caption, color = Nf.Text)
                    }
                }
                Text(
                    crash.summary,
                    style = Type.Label,
                    color = Nf.Text,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Text(
                    crash.trace,
                    style = Type.Caption.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp),
                    color = Nf.TextDim,
                    maxLines = if (expandCrash) Int.MAX_VALUE else 6,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 8.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Nf.Ink)
                        .border(1.dp, Nf.Line, RoundedCornerShape(14.dp))
                        .pressable(0.99f) { expandCrash = !expandCrash }
                        .padding(12.dp),
                )
                Text(
                    if (expandCrash) "Свернуть стек" else "Нажмите, чтобы развернуть полный стек",
                    style = Type.Caption,
                    color = Nf.TextMute,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Card(padding = 6.dp) {
            NavRow(
                icon = Icons.Rounded.Science,
                tint = Nf.Violet,
                title = SettingsSection.Labs.title,
                summary = labsSummary(labs),
                badge = if (labs != LabsSettings()) Nf.Violet else null,
                onClick = {
                    haptics.tick()
                    onOpenLabs()
                },
            )
        }

        Spacer(Modifier.height(12.dp))
        Card {
            SettingTitle("Отчёт для баг-репорта", "Сводка устройства, последний сбой и журнал без личных данных")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.weight(1f).height(46.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Brush.horizontalGradient(listOf(Nf.Violet, Nf.AccentEnd)))
                        .pressable(0.95f) { haptics.confirm(); shareReport() }
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Share, null, tint = Nf.Ink, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Отправить .txt", style = Type.Label, color = Nf.Ink, maxLines = 1)
                }
                Row(
                    Modifier.weight(1f).height(46.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(Nf.SurfaceHi)
                        .border(1.dp, Nf.Line, RoundedCornerShape(15.dp))
                        .pressable(0.95f) { haptics.tick(); copyReport() }
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, tint = Nf.TextDim, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(7.dp))
                    Text("Скопировать", style = Type.Label, color = Nf.Text, maxLines = 1)
                }
            }
            Divider()
            DebugInfoRow("Сборка", "${summary.versionName} (${summary.versionCode}) · ${summary.buildType}")
            DebugInfoRow("Устройство", summary.device)
            DebugInfoRow("Android", "${summary.androidVersion} (API ${summary.apiLevel})")
            DebugInfoRow("Сеть", if (online) "Онлайн" else "Офлайн", valueColor = if (online) Nf.Mint else Nf.Amber)
            DebugInfoRow("Зеркало", summary.mirror)
            DebugInfoRow("Видеоканал", summary.channel)
            DebugInfoRow("Иконка", activeIcon.title)
            DebugInfoRow("Оформление", appearanceSummary(LocalAppearance.current))
            DebugInfoRow("Эксперименты", labsSummary(labs))
            DebugInfoRow("Кэш / Загрузки", "${summary.cacheSize} / ${summary.downloadsSize}")
        }

        Spacer(Modifier.height(12.dp))
        Card {
            SettingTitle("Инструменты тестера", "Ручные проверки уведомлений и отладки")
            DebugActionRow(
                icon = Icons.Rounded.NotificationsActive,
                tint = Nf.Mint,
                title = "Проверить новые серии",
                subtitle = "Запустить реальную фоновую проверку сейчас",
            ) {
                haptics.tick()
                EpisodeAlerts.checkNow(ctx, demo = false)
                onNotice("Проверка новых серий запущена", false)
            }
            Divider()
            DebugActionRow(
                icon = Icons.Rounded.BugReport,
                tint = Nf.Amber,
                title = "Тестовое уведомление",
                subtitle = "Имитировать выход серии для проверки пуша",
            ) {
                haptics.tick()
                EpisodeAlerts.checkNow(ctx, demo = true)
                onNotice("Тестовая проверка отправлена в очередь", false)
            }
            Divider()
            DebugActionRow(
                icon = Icons.Rounded.AutoAwesome,
                tint = Nf.Violet,
                title = "Экран приветствия",
                subtitle = "Показать онбординг первого запуска",
            ) {
                haptics.tick()
                onWelcome()
            }
            Divider()
            val canClear = events.isNotEmpty() || lastCrash != null
            val clearSummary = when {
                events.isEmpty() && lastCrash == null -> "Пусто"
                events.isEmpty() -> "Есть сохранённый сбой"
                else -> "${events.size} ${plural(events.size, "событие", "события", "событий")}" +
                    if (lastCrash != null) " + сбой" else ""
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(Nf.Ink), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.DeleteOutline, null, tint = Nf.TextDim, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Очистить журнал", style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text)
                    Text(clearSummary, style = Type.Caption, color = Nf.TextMute)
                }
                Row(
                    Modifier.clip(CircleShape)
                        .background(if (canClear) Nf.Red.copy(alpha = 0.12f) else Nf.Ink)
                        .pressable(0.92f, enabled = canClear) {
                            haptics.tick()
                            DebugLog.clear()
                            onNotice("Журнал и сбой очищены", false)
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.DeleteOutline, null, tint = if (canClear) Nf.Red else Nf.TextMute, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Очистить", style = Type.Label, color = if (canClear) Nf.Red else Nf.TextMute)
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Card {
            SettingTitle("Журнал событий", "В памяти: ${events.size} из ${DebugLog.MAX_EVENTS}")
            Segmented(
                options = DebugLogFilter.entries.map { it to it.label },
                selected = filter,
                onPick = {
                    if (it != filter) {
                        haptics.tick()
                        filter = it
                        showAllEvents = false
                    }
                },
            )
            Spacer(Modifier.height(12.dp))
            if (visibleEvents.isEmpty()) {
                Text(
                    if (filter == DebugLogFilter.Issues) "Предупреждений и ошибок пока нет" else "Журнал пуст",
                    style = Type.Caption,
                    color = Nf.TextMute,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    visibleEvents.forEach { ev ->
                        val lvlColor = when (ev.level) {
                            DebugLevel.Info -> Nf.TextMute
                            DebugLevel.Warn -> Nf.Amber
                            DebugLevel.Error -> Nf.Red
                        }
                        Column(
                            Modifier.fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Nf.Ink)
                                .border(1.dp, Nf.Line.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    ev.level.code,
                                    style = Type.Caption.copy(fontFamily = FontFamily.Monospace, fontSize = 10.sp),
                                    color = lvlColor,
                                    modifier = Modifier.clip(RoundedCornerShape(6.dp))
                                        .background(lvlColor.copy(alpha = 0.14f))
                                        .padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(ev.tag, style = Type.Label.copy(fontSize = 12.sp), color = Nf.Text)
                                Spacer(Modifier.weight(1f))
                                Text(
                                    formatDebugTime(ev.timeMs),
                                    style = Type.Caption.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp),
                                    color = Nf.TextMute,
                                )
                            }
                            Text(
                                ev.message,
                                style = Type.Caption.copy(fontFamily = FontFamily.Monospace, fontSize = 11.5.sp, lineHeight = 16.sp),
                                color = Nf.TextDim,
                                modifier = Modifier.padding(top = 5.dp),
                            )
                        }
                    }
                }
                if (filtered.size > 25 && !showAllEvents) {
                    Box(
                        Modifier.padding(top = 10.dp).fillMaxWidth().height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Nf.Ink)
                            .border(1.dp, Nf.Line, RoundedCornerShape(12.dp))
                            .pressable(0.96f) { showAllEvents = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Показать все (${filtered.size})", style = Type.Label, color = Nf.TextDim)
                    }
                }
            }
        }
    }
}

@Composable
private fun LabsSection(
    vm: SettingsVm,
    onOpenDemoWrapped: () -> Unit,
    onShowNewYear: () -> Unit,
    onNotice: (String, Boolean) -> Unit,
) {
    val haptics = rememberNfHaptics()
    val padH = rememberScreenLayout().horizontalPadding
    val labs by vm.labs.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(horizontal = padH).fillMaxWidth().clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(Nf.Violet.copy(alpha = 0.18f), Nf.AccentEnd.copy(alpha = 0.08f), Nf.Surface)))
                .border(1.dp, Nf.Violet.copy(alpha = 0.34f), RoundedCornerShape(24.dp))
                .padding(20.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(13.dp))
                        .background(Nf.Violet.copy(alpha = 0.18f))
                        .border(1.dp, Nf.Violet.copy(alpha = 0.35f), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Science, null, tint = Nf.Violet, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "LABS",
                    style = Type.Overline.copy(fontSize = 10.5.sp),
                    color = Nf.Violet,
                    modifier = Modifier.clip(CircleShape)
                        .background(Nf.Violet.copy(alpha = 0.15f))
                        .border(1.dp, Nf.Violet.copy(alpha = 0.32f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
            Text("Экспериментальные настройки", style = Type.Title.copy(fontSize = 16.5.sp), color = Nf.Text, modifier = Modifier.padding(top = 14.dp))
            Text(
                "Флаги для проверки сезонных эффектов и будущих функций в разработке. Изменения действуют мгновенно и не попадают в резервную копию.",
                style = Type.Caption,
                color = Nf.TextDim,
                modifier = Modifier.padding(top = 6.dp),
            )
        }

        Spacer(Modifier.height(12.dp))
        Card {
            SettingTitle("Зимнее оформление", "Принудительно включить или отключить независимо от даты и настроек")
            Segmented(
                options = WinterOverride.entries.map { it to it.title },
                selected = labs.winterOverride,
                onPick = { picked ->
                    if (labs.winterOverride != picked) {
                        haptics.tick()
                        vm.updateLabs { it.copy(winterOverride = picked) }
                    }
                },
            )
            Divider()
            SettingTitle("Новогодняя ночь", "Режим поздравления и праздничного отсчёта")
            Segmented(
                options = NewYearNightOverride.entries.map { it to it.title },
                selected = labs.newYearNightOverride,
                onPick = { picked ->
                    if (labs.newYearNightOverride != picked) {
                        haptics.tick()
                        vm.updateLabs { it.copy(newYearNightOverride = picked) }
                    }
                },
            )
        }

        Spacer(Modifier.height(12.dp))
        val labsWrappedYear = wrappedTargetYear(LocalTodayDate.current)
        Card {
            SettingTitle("Быстрые проверки", "Запуск сезонных экранов и сброс состояний")
            DebugActionRow(
                icon = Icons.Rounded.AcUnit,
                tint = Nf.Violet,
                title = "Открыть Итоги\u00A0$labsWrappedYear (демо)",
                subtitle = "Показывает все слайды с тестовыми данными",
            ) {
                haptics.tick()
                onOpenDemoWrapped()
            }
            Divider()
            DebugActionRow(
                icon = Icons.Rounded.Celebration,
                tint = Nf.Amber,
                title = "Показать новогоднее поздравление",
                subtitle = "Принудительно открыть новогоднее окно сейчас",
            ) {
                haptics.confirm()
                onShowNewYear()
            }
            Divider()
            DebugActionRow(
                icon = Icons.Rounded.AutoAwesome,
                tint = Nf.Mint,
                title = "Вернуть баннер Итогов на Главную",
                subtitle = "Снова покажет приглашение, если вы его смахнули",
            ) {
                haptics.tick()
                vm.resetWrappedDismissed()
                onNotice("Баннер Итогов снова появится на Главной", false)
            }
        }

        AnimatedVisibility(
            visible = labs != LabsSettings(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Box(
                Modifier
                    .padding(horizontal = padH)
                    .padding(top = 12.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Nf.Surface)
                    .border(1.dp, Nf.Line, RoundedCornerShape(18.dp))
                    .pressable(0.97f) {
                        haptics.tick()
                        vm.resetLabs()
                        onNotice("Эксперименты сброшены", false)
                    }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.RestartAlt, null, tint = Nf.TextDim, modifier = Modifier.size(18.dp))
                    Text("Сбросить все эксперименты", style = Type.Label, color = Nf.TextDim)
                }
            }
        }
    }
}

@Composable
private fun DebugInfoRow(label: String, value: String, valueColor: Color = Nf.TextDim) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = Type.Caption, color = Nf.TextMute)
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            style = Type.Caption.copy(fontSize = 12.5.sp),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DebugActionRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).pressable(0.97f, onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(tint.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text)
            Text(subtitle, style = Type.Caption, color = Nf.TextMute)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = Nf.TextMute, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun SupportSection(onCopied: () -> Unit) {
    val ctx = LocalContext.current
    val haptics = rememberNfHaptics()
    val padH = rememberScreenLayout().horizontalPadding
    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier.padding(horizontal = padH).fillMaxWidth().clip(RoundedCornerShape(26.dp))
                .background(Brush.linearGradient(listOf(Nf.Violet.copy(alpha = 0.16f), Nf.AccentEnd.copy(alpha = 0.10f), Nf.Surface)))
                .border(1.dp, Nf.Violet.copy(alpha = 0.26f), RoundedCornerShape(26.dp))
                .padding(22.dp),
        ) {
            Box(
                Modifier.size(56.dp).clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(listOf(Nf.Violet.copy(alpha = 0.26f), Nf.AccentEnd.copy(alpha = 0.18f))))
                    .border(1.dp, Nf.Violet.copy(alpha = 0.35f), RoundedCornerShape(18.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Favorite, null, tint = Nf.Violet, modifier = Modifier.size(26.dp))
            }
            Text(
                "Поддержать Neifur 365",
                style = Type.Display.copy(fontSize = 19.sp),
                color = Nf.Text,
                modifier = Modifier.padding(top = 18.dp),
            )
            Text(
                "Приложение делается с душой, без рекламы и трекеров. Если Neifur 365 радует каждый день, вы можете поддержать автора донатом на Boosty — это помогает выпускать новые обновления.",
                style = Type.Body,
                color = Nf.TextDim,
                modifier = Modifier.padding(top = 8.dp),
            )
            Row(
                Modifier.padding(top = 20.dp).fillMaxWidth().height(50.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.horizontalGradient(listOf(Nf.Violet, Nf.AccentEnd)))
                    .pressable(0.96f) { haptics.confirm(); openUrl(ctx, BOOSTY_URL) }
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.Favorite, null, tint = Nf.Ink, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Поддержать на Boosty", style = Type.Title.copy(fontSize = 15.sp), color = Nf.Ink)
                Spacer(Modifier.width(8.dp))
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = Nf.Ink, modifier = Modifier.size(17.dp))
            }
            Row(
                Modifier.padding(top = 10.dp).fillMaxWidth().height(42.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Nf.Ink.copy(alpha = 0.55f))
                    .border(1.dp, Nf.Line, RoundedCornerShape(14.dp))
                    .pressable(0.97f) {
                        haptics.tick()
                        ctx.getSystemService(ClipboardManager::class.java)
                            ?.setPrimaryClip(ClipData.newPlainText("Boosty", BOOSTY_URL))
                        onCopied()
                    }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.ContentCopy, null, tint = Nf.TextDim, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(7.dp))
                Text("boosty.to/kovidoff", style = Type.Label, color = Nf.TextDim)
            }
        }
        Text(
            "Все функции приложения всегда остаются бесплатными для всех. Спасибо, что вы с нами!",
            style = Type.Caption,
            color = Nf.TextMute,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = padH + 10.dp, vertical = 18.dp),
        )
    }
}

@Composable
private fun H365VaultCard(vm: SettingsVm, onOpen: () -> Unit) {
    val rose = Color(0xFFFF4D8D)
    val flagSecure by vm.h365FlagSecure.collectAsStateWithLifecycle()
    val blurPosters by vm.h365BlurPosters.collectAsStateWithLifecycle()
    val autoLock by vm.h365AutoLock.collectAsStateWithLifecycle()
    val quickEntry by vm.h365QuickEntry.collectAsStateWithLifecycle()
    val activeMirror by vm.h365Mirror.collectAsStateWithLifecycle()
    val account by vm.h365Account.collectAsStateWithLifecycle()
    var confirmWipe by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { if (vm.h365Mirrors == null) vm.checkH365Mirrors() }

    val subtitle = when (val acc = account) {
        is AccountState.SignedIn -> "${acc.profile.name} · отдельная история"
        else -> "Отдельный каталог и история"
    }

    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(13.dp))
                    .background(rose.copy(alpha = 0.16f))
                    .border(1.dp, rose.copy(alpha = 0.35f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Favorite, null, tint = rose, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Скрытый режим H365", style = Type.Title, color = Nf.Text, maxLines = 1)
                Text(subtitle, style = Type.Caption, color = Nf.TextMute, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
            }
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(Nf.Ink)
                    .pressable(0.88f, enabled = !vm.h365MirrorsBusy) { vm.checkH365Mirrors() },
                contentAlignment = Alignment.Center,
            ) {
                if (vm.h365MirrorsBusy) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = rose)
                else Icon(Icons.Rounded.Refresh, "Проверить адреса H365", tint = Nf.TextDim, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(14.dp))
                .background(Brush.horizontalGradient(listOf(rose, Color(0xFFFF7AA8))))
                .pressable(0.97f, onClick = onOpen),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.Favorite, null, tint = Nf.Ink, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Открыть H365", style = Type.Title.copy(fontSize = 15.sp), color = Nf.Ink)
        }
        Spacer(Modifier.height(12.dp))
        val mirrorList = vm.h365Mirrors
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            H365_BUILTIN_MIRRORS.forEach { host ->
                val st = mirrorList?.firstOrNull { it.host == host }
                val on = activeMirror == host || (activeMirror == null && host == H365_BUILTIN_MIRRORS.first())
                val progress by animateFloatAsState(if (on) 1f else 0f, NfMotion.quickSpec(), label = "h365-m-$host")
                val bg = lerp(Nf.Ink.compositeOver(Nf.Surface), rose.copy(alpha = 0.16f).compositeOver(Nf.Surface), progress)
                val br = lerp(Nf.Line.compositeOver(Nf.Surface), rose.copy(alpha = 0.55f).compositeOver(Nf.Surface), progress)
                val statusLabel = when (st?.health) {
                    MirrorHealth.Ok -> "${st.millis} мс"
                    MirrorHealth.Slow -> "${st.millis} мс"
                    MirrorHealth.Blocked -> "блок"
                    MirrorHealth.Down -> "оффлайн"
                    null -> "…"
                }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(13.dp))
                        .background(bg)
                        .border(1.dp, br, RoundedCornerShape(13.dp))
                        .pressable(0.95f) { vm.pickH365Mirror(host) }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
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
        Divider()
        ToggleRow(
            Icons.Rounded.Lock, "Защита от скриншотов",
            "Скрывает экран в «Недавних» и блокирует снимки экрана",
            flagSecure,
        ) { vm.setH365FlagSecure(it) }
        Divider()
        ToggleRow(
            Icons.Rounded.Visibility, "Размывать обложки",
            "Мягкий блюр постеров внутри H365 (переключается и в шапке)",
            blurPosters,
        ) { vm.setH365BlurPosters(it) }
        Divider()
        ToggleRow(
            Icons.AutoMirrored.Rounded.Logout, "Выходить при сворачивании",
            "Автоматически закрывает H365 и чистит кэш обложек при уходе в фон",
            autoLock,
        ) { vm.setH365AutoLock(it) }
        Divider()
        ToggleRow(
            Icons.Rounded.Bolt, "Быстрый вход",
            "Долгое нажатие на вкладку «Настройки» открывает H365",
            quickEntry,
        ) { vm.setH365QuickEntry(it) }
        Spacer(Modifier.height(12.dp))
        Row(
            Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(13.dp))
                .background(Nf.Red.copy(alpha = 0.12f))
                .border(1.dp, Nf.Red.copy(alpha = 0.35f), RoundedCornerShape(13.dp))
                .pressable(0.97f) { confirmWipe = true },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.DeleteOutline, null, tint = Nf.Red, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(7.dp))
            Text("Скрыть и очистить всё", style = Type.Label, color = Nf.Red)
        }
    }

    if (confirmWipe) {
        NfDialog(
            title = "Скрыть и очистить H365?",
            message = "Удалит отдельную сессию, историю, привязки и скроет карточку из Настроек. Основной Neifur 365 не затронется.",
            confirmText = "Очистить и скрыть",
            destructive = true,
            onConfirm = { confirmWipe = false; vm.wipeH365() },
            onDismiss = { confirmWipe = false },
        )
    }
}

@Composable
private fun AboutSection(
    vm: SettingsVm,
    onOpenSupport: () -> Unit,
) {
    val ctx = LocalContext.current
    val updateState by vm.updateState.collectAsStateWithLifecycle()
    val autoCheck by vm.autoCheckUpdates.collectAsStateWithLifecycle()
    var showSheet by remember { mutableStateOf<UpdateInfo?>(null) }

    Column {
        Card {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Wordmark()
                Text(
                    "Версия ${BuildConfig.VERSION_NAME} (сборка ${BuildConfig.VERSION_CODE})",
                    style = Type.Label,
                    color = Nf.TextDim,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Text(
                    "Неофициальный клиент Anime 365 без рекламы и трекеров",
                    style = Type.Caption,
                    color = Nf.TextMute,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Card {
            SettingTitle("Обновления", "Проверка новых версий в Telegram-канале @neifur365")
            when (val st = updateState) {
                UpdateCheckState.Idle -> Text(
                    "Нажмите кнопку ниже, чтобы проверить наличие новой версии.",
                    style = Type.Caption, color = Nf.TextMute,
                )
                UpdateCheckState.Checking -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Nf.Violet)
                    Spacer(Modifier.width(10.dp))
                    Text("Проверяю @neifur365…", style = Type.Body, color = Nf.TextDim)
                }
                is UpdateCheckState.UpToDate -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Check, null, tint = Nf.Mint, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Установлена актуальная версия", style = Type.Body, color = Nf.Mint)
                }
                is UpdateCheckState.Error -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.WarningAmber, null, tint = Nf.Amber, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(st.message, style = Type.Caption, color = Nf.Amber)
                }
                is UpdateCheckState.Available -> Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .background(Nf.Mint.copy(alpha = 0.10f))
                        .border(1.dp, Nf.Mint.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
                        .padding(14.dp),
                ) {
                    Text("Доступна версия ${st.info.version}", style = Type.Title.copy(fontSize = 15.sp), color = Nf.Mint)
                    Text(
                        if (st.info.source == app.neifur.core.UpdateSource.Telegram) "Опубликовано в @neifur365" else "Найдено на GitHub Releases",
                        style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 2.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(12.dp))
                            .background(Nf.Mint)
                            .pressable(0.97f) { showSheet = st.info },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Send, null, tint = Nf.Ink, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Что нового и скачать", style = Type.Label, color = Nf.Ink)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            val busy = updateState is UpdateCheckState.Checking
            Row(
                Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp))
                    .background(Nf.Violet.copy(alpha = if (busy) 0.08f else 0.16f))
                    .border(1.dp, Nf.Violet.copy(alpha = if (busy) 0.2f else 0.4f), RoundedCornerShape(14.dp))
                    .pressable(0.97f, enabled = !busy) { vm.checkUpdates() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.Refresh, null, tint = Nf.Violet, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Проверить обновления", style = Type.Label, color = Nf.Text)
            }
            Divider()
            ToggleRow(
                Icons.Rounded.Update, "Автопроверка обновлений",
                "Раз в 12 часов тихо проверяет новые версии в @neifur365",
                autoCheck,
            ) { vm.setAutoCheckUpdates(it) }
        }

        Spacer(Modifier.height(12.dp))
        Card(padding = 6.dp) {
            NavRow(
                icon = Icons.AutoMirrored.Rounded.Send, tint = Nf.Violet, title = "Telegram-канал",
                summary = "@neifur365 · релизы и новости",
            ) { openTelegramChannel(ctx) }
            RowDivider()
            NavRow(
                icon = Icons.AutoMirrored.Rounded.OpenInNew, tint = Nf.Violet, title = "GitHub",
                summary = "kovidoff/Neifur365 · код и релизы",
            ) { openUrl(ctx, GITHUB_REPO_URL) }
            RowDivider()
            NavRow(
                icon = Icons.Rounded.Favorite, tint = Nf.Violet, title = "Поддержать на Boosty",
                summary = "boosty.to/kovidoff",
            ) { onOpenSupport() }
        }
    }

    showSheet?.let { info ->
        UpdateDetailsSheet(info = info, onDismiss = { showSheet = null })
    }
}

// --- live summaries for the hub ------------------------------------------------------------------------

internal fun playerSummary(quality: Int, seekStep: Int, holdBoost: Boolean): String =
    listOfNotNull("${quality}p", "±$seekStep с", if (holdBoost) "2× удержание" else null).joinToString(" · ")

internal fun translationSummary(kind: String, favouriteCount: Int): String {
    val base = when (kind) { "SubRu" -> "Субтитры"; "Raw" -> "Оригинал"; else -> "Озвучка" }
    return if (favouriteCount > 0) "$base · $favouriteCount ${plural(favouriteCount, "любимая", "любимые", "любимых")}" else base
}

internal fun alertsSummary(signedIn: Boolean, enabled: Boolean, permitted: Boolean, myStudio: Boolean): Pair<String, Boolean> = when {
    !signedIn -> "Нужен вход в аккаунт" to false
    !enabled -> "Выключены" to false
    !permitted -> "Нет разрешения системы" to true
    myStudio -> "Включены · моя студия" to false
    else -> "Включены · любой перевод" to false
}

internal fun connectionSummary(activeMirror: String?, anyMirrorWorking: Boolean?, channelLabel: String?): Pair<String, Boolean> = when {
    anyMirrorWorking == false -> "Нет рабочих адресов" to true
    activeMirror != null && channelLabel != null -> "$activeMirror · $channelLabel" to false
    activeMirror != null -> activeMirror to false
    else -> "Адреса, каналы и ссылки" to false
}

internal fun dataSummary(cacheBytes: Long?, titleCount: Int, downloadBytes: Long = 0L): String {
    val parts = buildList {
        if (downloadBytes > 0L) add("загрузки ${formatBytes(downloadBytes)}")
        cacheBytes?.let { b -> add("кэш " + if (b < 1L shl 20) "< 1 МБ" else "${b / (1L shl 20)} МБ") }
        if (titleCount > 0) add("$titleCount ${plural(titleCount, "тайтл", "тайтла", "тайтлов")}")
    }
    return if (parts.isEmpty()) "История пуста" else parts.joinToString(" · ").replaceFirstChar { it.uppercase() }
}

// --- supported links (Android 12+ Open by default) -----------------------------------------------------

private data class AppLinksState(val managed: Boolean, val allowed: Boolean, val enabled: Int, val total: Int)

private fun readAppLinks(ctx: android.content.Context): AppLinksState {
    if (Build.VERSION.SDK_INT < 31) return AppLinksState(managed = false, allowed = true, enabled = 0, total = 0)
    return runCatching {
        val mgr = ctx.getSystemService(android.content.pm.verify.domain.DomainVerificationManager::class.java)
        val st = mgr?.getDomainVerificationUserState(ctx.packageName) ?: return AppLinksState(false, true, 0, 0)
        val map = st.hostToStateMap
        val on = map.values.count {
            it == android.content.pm.verify.domain.DomainVerificationUserState.DOMAIN_STATE_SELECTED ||
                it == android.content.pm.verify.domain.DomainVerificationUserState.DOMAIN_STATE_VERIFIED
        }
        AppLinksState(managed = true, allowed = st.isLinkHandlingAllowed, enabled = on, total = map.size)
    }.getOrDefault(AppLinksState(managed = false, allowed = true, enabled = 0, total = 0))
}

private fun openSupportedLinksSettings(ctx: android.content.Context) {
    val pkg = android.net.Uri.fromParts("package", ctx.packageName, null)
    val primary = if (Build.VERSION.SDK_INT >= 31) {
        android.content.Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, pkg)
    } else {
        android.content.Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)
    }
    if (runCatching { ctx.startActivity(primary.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }.isFailure) {
        runCatching {
            ctx.startActivity(
                android.content.Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg)
                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

@Composable
private fun AppLinksCard() {
    val ctx = LocalContext.current
    var st by remember { mutableStateOf(readAppLinks(ctx)) }
    LifecycleResumeEffect(Unit) { st = readAppLinks(ctx); onPauseOrDispose {} }
    val active = st.managed && st.allowed && st.enabled > 0
    val tint = if (active) Nf.Mint else Nf.Violet
    val statusText = when {
        active -> "Включено · ${st.enabled} из ${st.total} адресов"
        st.managed && !st.allowed -> "Открытие ссылок выключено в системе"
        st.managed -> "Не настроено · сейчас открываются в браузере"
        else -> "Открывать страницы каталога в Neifur 365"
    }
    val statusColor = when {
        active -> Nf.Mint
        st.managed && !st.allowed -> Nf.Amber
        else -> Nf.TextMute
    }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(13.dp))
                    .background(tint.copy(alpha = 0.14f)).border(1.dp, tint.copy(alpha = 0.22f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Link, null, tint = tint, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Ссылки Anime 365", style = Type.Title, color = Nf.Text)
                Text(statusText, style = Type.Caption, color = statusColor, modifier = Modifier.padding(top = 2.dp))
            }
        }
        Text(
            "Включите адреса anime365.ru и зеркал в системном окне «Открывать по умолчанию» — тогда ссылки на тайтлы из мессенджеров и браузера будут открываться сразу здесь.",
            style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(top = 12.dp, bottom = 14.dp),
        )
        Row(
            Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp))
                .background(Nf.Violet.copy(alpha = 0.14f)).border(1.dp, Nf.Violet.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                .pressable(0.97f) { openSupportedLinksSettings(ctx) }.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = Nf.Violet, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Выбрать поддерживаемые ссылки", style = Type.Label, color = Nf.Text)
        }
    }
}

@Composable
private fun NavRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    summary: String,
    summaryColor: Color = Nf.TextMute,
    badge: Color? = null,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).pressable(0.985f, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
        } else {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(13.dp))
                    .background(tint.copy(alpha = 0.14f))
                    .border(1.dp, tint.copy(alpha = 0.22f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.Title.copy(fontSize = 15.5.sp), color = Nf.Text, maxLines = 1)
            Text(summary, style = Type.Caption, color = summaryColor, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }
        if (badge != null) {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(8.dp).clip(CircleShape).background(badge))
        }
        Spacer(Modifier.width(6.dp))
        Icon(Icons.Rounded.ChevronRight, null, tint = Nf.TextMute, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun RowDivider() =
    Box(Modifier.padding(start = 66.dp, end = 12.dp).fillMaxWidth().height(1.dp).background(Nf.Line.copy(alpha = 0.5f)))

// --- account -------------------------------------------------------------------------------------------

internal data class SubscriptionBadge(val title: String, val detail: String?, val warning: Boolean)

private val SUB_DATE_FMT = java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.forLanguageTag("ru"))

/** Formats the subscription status bar on the profile card, highlighting when ≤ 7 days remain. */
internal fun formatSubscriptionBadge(
    subscribed: Boolean?,
    untilIso: String?,
    today: java.time.LocalDate = java.time.LocalDate.now(),
): SubscriptionBadge? = when (subscribed) {
    false -> SubscriptionBadge("Подписка не активна", null, warning = true)
    true -> {
        val date = untilIso?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
        if (date == null) SubscriptionBadge("Подписка активна", null, warning = false)
        else {
            val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, date)
            val niceDate = "до ${date.format(SUB_DATE_FMT).replace(".", "")}"
            when {
                daysLeft < 0L -> SubscriptionBadge("Подписка истекла", niceDate, warning = true)
                daysLeft == 0L -> SubscriptionBadge("Истекает сегодня", niceDate, warning = true)
                daysLeft <= 7L -> SubscriptionBadge("Осталось $daysLeft дн.", niceDate, warning = true)
                else -> SubscriptionBadge("Подписка активна", niceDate, warning = false)
            }
        }
    }
    null -> null
}

private fun formatCount(n: Int): String {
    val s = n.toString()
    if (s.length <= 3) return s
    return buildString {
        s.forEachIndexed { i, ch ->
            if (i > 0 && (s.length - i) % 3 == 0) append(' ')
            append(ch)
        }
    }
}

@Composable
private fun AccountCard(vm: SettingsVm, onOpenGenre: (Int) -> Unit = {}, onOpenWrapped: () -> Unit = {}, onLogout: () -> Unit) {
    val state by vm.account.collectAsStateWithLifecycle()
    val lists by vm.lists.collectAsStateWithLifecycle()
    val labs by vm.labs.collectAsStateWithLifecycle()
    val winterActive = LocalWinterActive.current
    val today = LocalTodayDate.current
    val wrappedYear = remember(today) { wrappedTargetYear(today) }
    val ctx = LocalContext.current
    var signIn by remember { mutableStateOf(false) }
    val padH = rememberScreenLayout().horizontalPadding
    val accent = Nf.Violet
    val accentEnd = Nf.AccentEnd
    val countdown = remember(winterActive, labs.newYearNightOverride, today) {
        if (winterActive) winterCountdownText(today = today, override = labs.newYearNightOverride) else null
    }
    // Soft ambient radial glow avoids muddy diagonal color bands regardless of which accent preset is active.
    Box(
        Modifier.padding(horizontal = padH).fillMaxWidth().clip(RoundedCornerShape(26.dp))
            .background(Nf.Surface)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.18f), accentEnd.copy(alpha = 0.05f), Color.Transparent),
                        center = Offset(size.width * 0.16f, size.height * 0.10f),
                        radius = size.maxDimension * 0.92f,
                    )
                )
            }
            .border(1.dp, accent.copy(alpha = 0.24f), RoundedCornerShape(26.dp))
    ) {
        if (winterActive) {
            SnowfallOverlay(
                modifier = Modifier.matchParentSize(),
                count = 8,
                maxAlpha = 0.34f,
                fadeOutBottom = true,
            )
            FestiveGarlandBar(
                modifier = Modifier.align(Alignment.TopCenter).padding(horizontal = 14.dp),
            )
        }
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = if (winterActive) 24.dp else 18.dp, bottom = 18.dp)) {
        AnimatedContent(
            targetState = state,
            contentKey = { it::class },
            label = "acc",
            transitionSpec = { fadeIn(tween(NfMotion.Medium)) togetherWith fadeOut(tween(NfMotion.Fast)) },
        ) { s ->
            when (s) {
                AccountState.Unknown -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(46.dp).clip(CircleShape).shimmer())
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.fillMaxWidth(0.55f).height(13.dp).clip(CircleShape).shimmer())
                        Box(Modifier.fillMaxWidth(0.8f).height(10.dp).clip(CircleShape).shimmer())
                    }
                }
                is AccountState.SignedIn -> Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(62.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Nf.Violet, Nf.AccentEnd))).padding(2.5.dp)) {
                            AvatarImage(s.profile.avatarUrl, s.profile.name, Modifier.fillMaxSize().clip(CircleShape), iconSize = 26.dp)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.profile.name, style = Type.Display.copy(fontSize = 19.sp), color = Nf.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(if (s.profile.subscribed == false) Nf.Amber else Nf.Mint))
                                Spacer(Modifier.width(6.dp))
                                Text("Anime 365 · ID ${s.profile.id}", style = Type.Caption, color = Nf.TextDim, maxLines = 1)
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier.size(38.dp).clip(CircleShape).background(Nf.Ink.copy(alpha = 0.6f))
                                .border(1.dp, Nf.Line, CircleShape).pressable(0.88f, onClick = onLogout),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Logout, "Выйти", tint = Nf.TextDim, modifier = Modifier.size(18.dp))
                        }
                    }

                    // Dedicated subscription status bar (with end date or quick subscribe button).
                    val badge = remember(s.profile.subscribed, s.profile.subscribedUntil, today) {
                        formatSubscriptionBadge(s.profile.subscribed, s.profile.subscribedUntil, today = today)
                    }
                    if (badge != null) {
                        val tint = if (badge.warning) Nf.Amber else Nf.Mint
                        Row(
                            Modifier.padding(top = 14.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(tint.copy(alpha = 0.11f)).border(1.dp, tint.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 13.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                if (s.profile.subscribed == false) Icons.Rounded.Lock else Icons.Rounded.Verified,
                                null, tint = tint, modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(badge.title, style = Type.Label, color = tint, maxLines = 1, modifier = Modifier.weight(1f))
                            when {
                                s.profile.subscribed == false && vm.base != null -> Text(
                                    "Оформить", style = Type.Label, color = Nf.Ink,
                                    modifier = Modifier.clip(CircleShape).background(Nf.Amber)
                                        .pressable(0.92f) { vm.base?.let { b -> openUrl(ctx, "$b/support/index") } }
                                        .padding(horizontal = 11.dp, vertical = 5.dp),
                                )
                                badge.detail != null -> Text(
                                    badge.detail, style = Type.Caption.copy(fontSize = 12.5.sp),
                                    color = Nf.Text.copy(alpha = 0.9f), maxLines = 1,
                                )
                            }
                        }
                    }

                    // Live collection snapshot from already-loaded lists (tapping opens full WatchStatsSheet).
                    var statsOpen by remember { mutableStateOf(false) }
                    if (lists.loaded && lists.titles.isNotEmpty()) {
                        val watching = remember(lists) { lists.count(ListStatus.Watching) }
                        val completed = remember(lists) { lists.count(ListStatus.Completed) }
                        val episodes = remember(lists) { lists.titles.values.sumOf { it.entry.watched } }
                        Row(
                            Modifier.padding(top = 10.dp).fillMaxWidth().pressable(0.98f) { statsOpen = true },
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ProfileStatTile(formatCount(watching), "Смотрю", Nf.Mint, Modifier.weight(1f))
                            ProfileStatTile(formatCount(completed), "Просмотрено", statusColor(ListStatus.Completed), Modifier.weight(1f))
                            ProfileStatTile(formatCount(episodes), "Серий", Nf.Violet, Modifier.weight(1f))
                        }
                    }
                    if (statsOpen) {
                        WatchStatsSheet(
                            profile = s.profile,
                            lists = lists,
                            onDismiss = { statsOpen = false },
                            onRetry = vm::refreshLists,
                            onOpenGenre = onOpenGenre,
                            onOpenWrapped = onOpenWrapped,
                        )
                    }

                    if (winterActive && (countdown != null || (lists.loaded && lists.titles.isNotEmpty()))) {
                        val hasWrapped = lists.loaded && lists.titles.isNotEmpty()
                        BoxWithConstraints(Modifier.padding(top = 12.dp).fillMaxWidth()) {
                            val stackVertical = countdown != null && hasWrapped &&
                                (maxWidth < 340.dp || countdown.length > 14)
                            if (stackVertical) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(Nf.Ink.copy(alpha = 0.55f))
                                            .border(1.dp, Nf.Line, RoundedCornerShape(13.dp))
                                            .padding(horizontal = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.AcUnit, null, tint = Nf.Violet, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(7.dp))
                                        Text(countdown, style = Type.Caption, color = Nf.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(38.dp)
                                            .clip(RoundedCornerShape(13.dp))
                                            .background(Brush.horizontalGradient(listOf(Nf.Violet, Nf.AccentEnd)))
                                            .pressable(0.95f, onClick = onOpenWrapped)
                                            .padding(horizontal = 13.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, null, tint = Nf.Ink, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Итоги\u00A0$wrappedYear", style = Type.Label, color = Nf.Ink, maxLines = 1, softWrap = false)
                                    }
                                }
                            } else {
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (countdown != null) {
                                        Row(
                                            Modifier
                                                .weight(1f)
                                                .height(38.dp)
                                                .clip(RoundedCornerShape(13.dp))
                                                .background(Nf.Ink.copy(alpha = 0.55f))
                                                .border(1.dp, Nf.Line, RoundedCornerShape(13.dp))
                                                .padding(horizontal = 11.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(Icons.Rounded.AcUnit, null, tint = Nf.Violet, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(7.dp))
                                            Text(countdown, style = Type.Caption, color = Nf.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    if (hasWrapped) {
                                        Row(
                                            Modifier
                                                .then(if (countdown == null) Modifier.fillMaxWidth() else Modifier)
                                                .height(38.dp)
                                                .clip(RoundedCornerShape(13.dp))
                                                .background(Brush.horizontalGradient(listOf(Nf.Violet, Nf.AccentEnd)))
                                                .pressable(0.95f, onClick = onOpenWrapped)
                                                .padding(horizontal = 13.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(Icons.Rounded.AutoAwesome, null, tint = Nf.Ink, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Итоги\u00A0$wrappedYear", style = Type.Label, color = Nf.Ink, maxLines = 1, softWrap = false)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    vm.base?.let { b ->
                        Row(
                            Modifier.padding(top = 12.dp).fillMaxWidth().height(42.dp).clip(RoundedCornerShape(14.dp))
                                .background(Nf.Ink.copy(alpha = 0.55f)).border(1.dp, Nf.Line, RoundedCornerShape(14.dp))
                                .pressable(0.97f) { openUrl(ctx, "$b/users/profile") }.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = Nf.TextDim, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(7.dp))
                            Text("Профиль на сайте", style = Type.Label, color = Nf.Text)
                        }
                    }
                }
                AccountState.SignedOut -> Column {
                    Wordmark()
                    Text("Войдите, чтобы смотреть", style = Type.Title, color = Nf.Text, modifier = Modifier.padding(top = 14.dp))
                    Text(
                        "Видео Anime 365 доступно после входа. Списки и отметки о просмотре будут общими с сайтом.",
                        style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
                    )
                    PrimaryButton("Войти в Anime 365") { signIn = true }
                }
            }
        }
    }
    }
    if (signIn) SignInSheet(onDismiss = { signIn = false }, onDone = { signIn = false })
}

@Composable
private fun ProfileStatTile(value: String, label: String, accent: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(Nf.Ink.copy(alpha = 0.48f))
            .border(1.dp, Color(0x0DFFFFFF), RoundedCornerShape(14.dp)).padding(vertical = 9.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, style = Type.Title.copy(fontSize = 16.sp), color = Nf.Text, maxLines = 1)
        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(accent))
            Spacer(Modifier.width(4.dp))
            Text(label, style = Type.Caption.copy(fontSize = 11.sp), color = Nf.TextMute, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// --- mirrors -------------------------------------------------------------------------------------------

@Composable
private fun MirrorsCard(vm: SettingsVm) {
    val focus = LocalFocusManager.current
    val auto by vm.mirrorAuto.collectAsStateWithLifecycle()
    val list = vm.mirrors
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Адреса Anime 365", style = Type.Title, color = Nf.Text)
                val working = list?.count { it.ok }
                Text(
                    when {
                        list == null -> "Проверяю…"
                        working == 0 -> "Сейчас ни один не отвечает"
                        else -> "Работают $working из ${list.size}"
                    },
                    style = Type.Caption, color = if (working == 0) Nf.Red else Nf.TextMute, modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(Modifier.size(40.dp).clip(CircleShape).background(Nf.Ink).pressable(0.88f, enabled = !vm.mirrorsBusy) { vm.checkMirrors() }, contentAlignment = Alignment.Center) {
                if (vm.mirrorsBusy) CircularProgressIndicator(Modifier.size(18.dp), color = Nf.TextDim, strokeWidth = 2.dp)
                else Icon(Icons.Rounded.Refresh, "Проверить адреса", tint = Nf.TextDim, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Segmented(listOf(true to "Автовыбор", false to "Вручную"), auto) { vm.setAuto(it) }
        Text(
            if (auto) "Используется самый быстрый рабочий адрес. Если он перестанет отвечать, приложение переключится само"
            else "Используется выбранный адрес. Если он перестанет отвечать, приложение временно переключится на другой",
            style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(top = 8.dp, bottom = 10.dp),
        )
        Column(Modifier.animateContentSize()) {
            if (list == null) Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(14.dp)).shimmer())
            else list.forEach { m -> MirrorRow(m, auto, onPick = { vm.pickMirror(m.host) }, onRemove = { vm.removeMirror(m.host) }) }
        }
        Spacer(Modifier.height(10.dp))
        val inputBorder by animateColorAsState(
            when {
                vm.mirrorError != null -> Nf.Red.copy(alpha = 0.6f)
                vm.mirrorInput.isNotBlank() -> Nf.Violet.copy(alpha = 0.5f)
                else -> Nf.Line
            },
            NfMotion.colorSpec(), label = "m-in-br",
        )
        Row(
            Modifier.fillMaxWidth().height(46.dp).clip(RoundedCornerShape(14.dp)).background(Nf.Ink).border(1.dp, inputBorder, RoundedCornerShape(14.dp))
                .padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (vm.mirrorInput.isEmpty()) Text("Добавить свой адрес", style = Type.Label, color = Nf.TextMute)
                BasicTextField(
                    value = vm.mirrorInput,
                    onValueChange = { vm.mirrorInput = it; vm.mirrorError = null },
                    singleLine = true,
                    textStyle = Type.Body.copy(color = Nf.Text),
                    cursorBrush = SolidColor(Nf.Violet),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (vm.addMirror()) focus.clearFocus() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            AnimatedVisibility(vm.mirrorInput.isNotBlank(), enter = fadeIn(NfMotion.quickSpec()), exit = fadeOut(NfMotion.quickSpec())) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(Nf.Violet.copy(alpha = 0.2f)).pressable(0.88f) { if (vm.addMirror()) focus.clearFocus() }, contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Add, "Добавить", tint = Nf.Violet, modifier = Modifier.size(20.dp))
                }
            }
        }
        AnimatedVisibility(vm.mirrorError != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Text(vm.mirrorError.orEmpty(), style = Type.Caption, color = Nf.Red, modifier = Modifier.padding(top = 6.dp, start = 2.dp))
        }
        val ctx = LocalContext.current
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Официальные адреса сайта. smotret-anime.app работает из России без VPN",
                style = Type.Caption, color = Nf.TextMute, modifier = Modifier.weight(1f).padding(start = 2.dp),
            )
            vm.mirrors?.firstOrNull { it.active }?.let { m ->
                Text(
                    "Открыть сайт", style = Type.Label, color = Nf.Violet,
                    modifier = Modifier.clip(CircleShape).pressable(0.94f) { openUrl(ctx, "https://${m.host}") }.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/**
 * The account's video channel. Anime 365 serves video through several networks; from some places one of them
 * doesn't get through at all, and then nothing plays. Like the addresses above: the app can keep the fastest
 * working one by itself, or the viewer picks one.
 */
@Composable
private fun ChannelCard(vm: SettingsVm) {
    val st by vm.channel.collectAsStateWithLifecycle()
    val auto by vm.channelAuto.collectAsStateWithLifecycle()
    val setup = st.setup
    val allMeasured = setup != null && st.speeds.size == setup.channels.size
    val working = setup?.channels?.count { st.speeds[it.id]?.works == true } ?: 0
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Канал видео", style = Type.Title, color = Nf.Text)
                Text(
                    when {
                        setup == null -> "Узнаю каналы…"
                        st.testing -> "Проверяю скорость…"
                        allMeasured && working == 0 -> "Сейчас ни один не отвечает"
                        allMeasured -> "Работают $working из ${setup.channels.size}"
                        else -> "Через какую сеть Anime 365 отдаёт видео"
                    },
                    style = Type.Caption, color = if (allMeasured && working == 0) Nf.Red else Nf.TextMute,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(Nf.Ink).pressable(0.88f, enabled = setup != null && !st.testing) { vm.testChannels() },
                contentAlignment = Alignment.Center,
            ) {
                if (st.testing) CircularProgressIndicator(Modifier.size(18.dp), color = Nf.TextDim, strokeWidth = 2.dp)
                else Icon(Icons.Rounded.Speed, "Проверить скорость каналов", tint = Nf.TextDim, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
        Segmented(listOf(true to "Автовыбор", false to "Вручную"), auto) { vm.setChannelAuto(it) }
        Text(
            if (auto) "Приложение само проверяет канал и включает самый быстрый, если текущий не работает в вашей сети"
            else "Используется выбранный канал. Если видео не запустится, плеер всё равно подберёт рабочий",
            style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(top = 8.dp, bottom = 10.dp),
        )
        Column(Modifier.animateContentSize()) {
            when {
                setup == null && st.loadError != null -> Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nf.Ink)
                        .border(1.dp, Nf.Line, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(st.loadError!!, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "Повторить", style = Type.Label, color = Nf.Violet,
                        modifier = Modifier.clip(CircleShape).background(Nf.SurfaceHi).pressable(0.94f) { vm.reloadChannels() }.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
                setup == null -> Box(Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(14.dp)).shimmer())
                else -> setup.channels.forEach { ch ->
                    ChannelRow(
                        ch, active = ch.id == setup.current, auto = auto, byApp = st.pickedByApp, speed = st.speeds[ch.id],
                        measuring = ch.id in st.measuring, switching = st.switching == ch.id,
                        fastest = allMeasured && working > 1 && st.fastest?.id == ch.id,
                    ) { vm.pickChannel(ch) }
                }
            }
        }
        var lastNote by remember { mutableStateOf("") }
        if (st.note != null) lastNote = st.note!!
        AnimatedVisibility(st.note != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Text(lastNote, style = Type.Caption, color = Nf.TextDim, modifier = Modifier.padding(top = 10.dp, start = 2.dp))
        }
        // Manual mode after a test that found something faster: one tap to use it.
        val best: VideoChannel? = st.fastest
        AnimatedVisibility(
            !auto && !st.testing && best != null && setup != null && best.id != setup.current,
            enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut(),
        ) {
            val b: VideoChannel = best ?: return@AnimatedVisibility
            Row(
                Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Nf.Mint.copy(alpha = 0.12f))
                    .border(1.dp, Nf.Mint.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .pressable(0.98f) { vm.pickChannel(b) }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Check, null, tint = Nf.Mint, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text("Включить самый быстрый — «${b.label}»", style = Type.Label, color = Nf.Mint, modifier = Modifier.weight(1f))
            }
        }
        setup?.fromRussia?.let { ru ->
            Text(
                if (ru) "Anime 365 хранит отдельный канал для входа из России без VPN — здесь он. На сайте через VPN может стоять другой"
                else "Вы заходите не из России (или через VPN): здесь канал для этого случая. Для входа из России без VPN на сайте хранится отдельный",
                style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(top = 12.dp, start = 2.dp),
            )
        }
    }
}

@Composable
private fun ChannelRow(
    ch: VideoChannel, active: Boolean, auto: Boolean, byApp: Boolean, speed: ChannelSpeed?, measuring: Boolean, switching: Boolean,
    fastest: Boolean, onPick: () -> Unit,
) {
    val bg by animateColorAsState(if (active) Nf.Violet.copy(alpha = 0.12f) else Nf.Ink.copy(alpha = 0f), NfMotion.colorSpec(), label = "ch")
    val dot by animateColorAsState(
        when {
            speed == null -> Nf.Line
            speed.works -> Nf.Mint
            else -> Nf.Red
        },
        NfMotion.colorSpec(),
        label = "chd",
    )
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg).pressable(0.98f, enabled = !switching, onClick = onPick)
            .padding(start = 10.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(ch.label, style = Type.Title.copy(fontSize = 15.sp), color = if (speed?.works == false) Nf.TextMute else Nf.Text, maxLines = 1)
                if (fastest) Badge("быстрее всех", Nf.Mint)
            }
            Text(
                when {
                    active && auto -> "${ch.name} · выбран автоматически"
                    active && byApp -> "${ch.name} · выбран приложением"
                    active -> "${ch.name} · выбран вами"
                    else -> ch.name
                },
                style = Type.Caption, color = if (active) Nf.Violet else Nf.TextMute, maxLines = 1,
            )
        }
        Spacer(Modifier.width(8.dp))
        when {
            switching || measuring -> CircularProgressIndicator(Modifier.size(16.dp), color = Nf.TextDim, strokeWidth = 2.dp)
            speed != null -> Text(speed.label, style = Type.Label, color = if (speed.works) Nf.Mint else Nf.Red)
            active -> Icon(Icons.Rounded.Check, null, tint = Nf.Violet, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun MirrorRow(m: MirrorStatus, auto: Boolean, onPick: () -> Unit, onRemove: () -> Unit) {
    val bg by animateColorAsState(if (m.active) Nf.Violet.copy(alpha = 0.12f) else Nf.Ink.copy(alpha = 0f), NfMotion.colorSpec(), label = "mr")
    val (dot, label) = when (m.health) {
        MirrorHealth.Ok -> Nf.Mint to "${m.millis} мс"
        MirrorHealth.Slow -> Nf.Amber to "медленно · ${m.millis / 100 / 10.0} с"
        MirrorHealth.Blocked -> Nf.Amber to "защита Cloudflare"
        MirrorHealth.Down -> Nf.Red to "не отвечает"
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(bg).pressable(0.98f, enabled = m.ok, onClick = onPick)
            .padding(start = 10.dp, end = 4.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(m.host, style = Type.Title.copy(fontSize = 15.sp), color = if (m.ok) Nf.Text else Nf.TextMute, maxLines = 1)
                if (m.origin == MirrorOrigin.Custom) Badge("свой", Nf.Violet)
            }
            Text(if (m.active) (if (auto) "Используется · выбран автоматически" else "Используется · выбран вами") else label,
                style = Type.Caption, color = if (m.active) Nf.Violet else if (m.ok) Nf.TextMute else dot.copy(alpha = 0.85f))
        }
        if (m.active) Icon(Icons.Rounded.Check, null, tint = Nf.Violet, modifier = Modifier.padding(end = 6.dp).size(18.dp))
        if (m.origin == MirrorOrigin.Custom) Icon(
            Icons.Rounded.Close, "Удалить адрес", tint = Nf.TextMute,
            modifier = Modifier.size(36.dp).clip(CircleShape).pressable(0.88f, onClick = onRemove).padding(9.dp),
        )
    }
}

/** One quality choice: the height big, a word under it, and bars that show how sharp it is. */
@Composable
private fun RowScope.QualityTile(height: Int, caption: String, bars: Int, selected: Int, onPick: (Int) -> Unit) {
    val on = height == selected
    val tileSpec = NfMotion.colorSpec<Color>()
    val bgOn = Nf.Violet.copy(alpha = 0.16f).compositeOver(Nf.Surface)
    val bgOff = Nf.Ink.compositeOver(Nf.Surface)
    val brOn = Nf.Violet.copy(alpha = 0.6f).compositeOver(Nf.Surface)
    val brOff = Nf.Line.compositeOver(Nf.Surface)
    val bg by animateColorAsState(if (on) bgOn else bgOff, tileSpec, label = "qt")
    val br by animateColorAsState(if (on) brOn else brOff, tileSpec, label = "qtb")
    Column(
        Modifier.weight(1f).height(92.dp).pressable(0.95f) { onPick(height) }
            .clip(RoundedCornerShape(18.dp)).background(bg).border(1.dp, br, RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
            repeat(3) { i ->
                val lit = i < bars
                Box(
                    Modifier.width(5.dp).height((6 + i * 4).dp).clip(RoundedCornerShape(2.dp))
                        .background(if (lit) (if (on) Nf.Violet else Nf.TextDim) else Nf.Line)
                )
            }
        }
        Column {
            Text("${height}p", style = Type.Title.copy(fontSize = 17.sp), color = if (on) Nf.Text else Nf.TextDim)
            Text(caption, style = Type.Caption, color = if (on) Nf.Violet else Nf.TextMute, maxLines = 1)
        }
    }
}

/** One skip length: the matching rewind icon in a small square, the length, and what it's good for. */
@Composable
private fun RowScope.StepTile(sec: Int, icon: ImageVector, caption: String, selected: Int, onPick: (Int) -> Unit) {
    val on = sec == selected
    val tileSpec = NfMotion.colorSpec<Color>()
    val bgOn = Nf.Violet.copy(alpha = 0.16f).compositeOver(Nf.Surface)
    val bgOff = Nf.Ink.compositeOver(Nf.Surface)
    val brOn = Nf.Violet.copy(alpha = 0.6f).compositeOver(Nf.Surface)
    val brOff = Nf.Line.compositeOver(Nf.Surface)
    val boxOn = Nf.Violet.copy(alpha = 0.22f).compositeOver(bgOn)
    val boxOff = Nf.Surface
    val bg by animateColorAsState(if (on) bgOn else bgOff, tileSpec, label = "st")
    val br by animateColorAsState(if (on) brOn else brOff, tileSpec, label = "stb")
    val box by animateColorAsState(if (on) boxOn else boxOff, tileSpec, label = "sti")
    val iconTint by animateColorAsState(if (on) Nf.Violet else Nf.TextDim, tileSpec, label = "stit")
    val titleColor by animateColorAsState(if (on) Nf.Text else Nf.TextDim, tileSpec, label = "sttc")
    val capColor by animateColorAsState(if (on) Nf.Violet else Nf.TextMute, tileSpec, label = "stcc")
    Row(
        Modifier.weight(1f).height(68.dp).pressable(0.95f) { onPick(sec) }
            .clip(RoundedCornerShape(18.dp)).background(bg).border(1.dp, br, RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(box), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = iconTint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text("$sec секунд", style = Type.Title.copy(fontSize = 15.sp), color = titleColor, maxLines = 1)
            Text(caption, style = Type.Caption, color = capColor, maxLines = 1)
        }
    }
}

/** Smooth custom switch aligned with Neifur's dark surface & mint accent. */
@Composable
internal fun NeifurSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val progress by animateFloatAsState(if (checked) 1f else 0f, NfMotion.quickSpec(), label = "sw-p")
    val trackBg = lerp(Nf.Ink, Nf.Violet, progress)
    val trackBr = lerp(Nf.Line.compositeOver(Nf.Surface), Nf.Violet, progress)
    val thumbColor = lerp(Nf.TextDim, Nf.Ink, progress)
    val thumbX by animateDpAsState(
        if (checked) 23.dp else 3.dp,
        spring(dampingRatio = 0.78f, stiffness = 520f),
        label = "swThumbX",
    )
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .size(width = 48.dp, height = 28.dp)
            .clip(CircleShape)
            .background(trackBg)
            .border(1.dp, trackBr, CircleShape)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onValueChange = onCheckedChange,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .offset { IntOffset(thumbX.roundToPx(), 0) }
                .size(22.dp)
                .clip(CircleShape)
                .background(thumbColor)
        )
    }
}

/** A setting that is either on or off: icon, what it does, and a switch. The whole row toggles it. */
@Composable
private fun ToggleRow(icon: ImageVector, title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val progress by animateFloatAsState(if (checked) 1f else 0f, NfMotion.quickSpec(), label = "tg-p")
    val box = lerp(Nf.Ink.compositeOver(Nf.Surface), Nf.Violet.copy(alpha = 0.14f).compositeOver(Nf.Surface), progress)
    val boxBorder = lerp(Nf.Line.copy(alpha = 0.7f).compositeOver(Nf.Surface), Nf.Violet.copy(alpha = 0.36f).compositeOver(Nf.Surface), progress)
    val tint = lerp(Nf.TextDim, Nf.Violet, progress)
    Row(
        Modifier.fillMaxWidth().pressable(0.985f) { onChange(!checked) }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(box).border(1.dp, boxBorder, RoundedCornerShape(11.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text)
            Text(hint, style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(Modifier.width(10.dp))
        NeifurSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun RowScope.KindTile(key: String, icon: ImageVector, tint: Color, label: String, selected: String, onPick: (String) -> Unit) {
    val on = key == selected
    val tileSpec = NfMotion.colorSpec<Color>()
    val bgOn = tint.copy(alpha = 0.16f).compositeOver(Nf.Surface)
    val bgOff = Nf.Ink.compositeOver(Nf.Surface)
    val brOn = tint.copy(alpha = 0.6f).compositeOver(Nf.Surface)
    val brOff = Nf.Line.compositeOver(Nf.Surface)
    val bg by animateColorAsState(if (on) bgOn else bgOff, tileSpec, label = "kt")
    val br by animateColorAsState(if (on) brOn else brOff, tileSpec, label = "ktb")
    Column(
        Modifier.weight(1f).height(84.dp).pressable(0.95f) { onPick(key) }
            .clip(RoundedCornerShape(18.dp)).background(bg).border(1.dp, br, RoundedCornerShape(18.dp)),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = if (on) tint else Nf.TextDim, modifier = Modifier.size(24.dp))
        Text(label, style = Type.Label, color = if (on) Nf.Text else Nf.TextDim, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun StudioChip(key: String, name: String, onRemove: () -> Unit) {
    val voice = key.startsWith("Voice")
    val tint = if (voice) Nf.Pink else Nf.Violet
    Row(
        Modifier.clip(CircleShape).background(tint.copy(alpha = 0.12f)).border(1.dp, tint.copy(alpha = 0.3f), CircleShape)
            .padding(start = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (voice) Icons.Rounded.Mic else Icons.Rounded.ClosedCaption, null, tint = tint, modifier = Modifier.size(15.dp))
        Spacer(Modifier.width(6.dp))
        Text(name, style = Type.Label, color = Nf.Text, maxLines = 1)
        Icon(
            Icons.Rounded.Close, "Убрать $name", tint = Nf.TextMute,
            modifier = Modifier.size(32.dp).clip(CircleShape).pressable(0.88f, onClick = onRemove).padding(8.dp),
        )
    }
}

private fun openUrl(ctx: android.content.Context, url: String) {
    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
private fun Badge(text: String, color: Color) = Text(
    text, style = Type.Caption.copy(fontSize = 10.5.sp), color = color,
    modifier = Modifier.padding(start = 8.dp).clip(RoundedCornerShape(6.dp)).background(color.copy(alpha = 0.12f)).padding(horizontal = 6.dp, vertical = 1.dp),
)

// --- building blocks -----------------------------------------------------------------------------------

@Composable
private fun SectionLabel(text: String, padH: Dp = rememberScreenLayout().horizontalPadding) =
    Text(text.uppercase(), style = Type.Overline, color = Nf.TextMute, modifier = Modifier.padding(start = padH + 6.dp, top = 26.dp, bottom = 10.dp))

@Composable
private fun Card(padding: Dp = 18.dp, padH: Dp = rememberScreenLayout().horizontalPadding, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.padding(horizontal = padH).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Nf.Surface)
            .border(1.dp, Color(0x0DFFFFFF), RoundedCornerShape(24.dp)).padding(padding),
        content = content,
    )
}

@Composable
private fun SettingTitle(title: String, hint: String?) {
    Text(title, style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text)
    if (hint != null) Text(hint, style = Type.Caption, color = Nf.TextMute, modifier = Modifier.padding(top = 2.dp))
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun Divider(inset: Dp = 0.dp) =
    Box(Modifier.padding(start = inset, top = 16.dp, bottom = 16.dp).fillMaxWidth().height(1.dp).background(Nf.Line.copy(alpha = 0.6f)))

/** Segmented control whose highlight slides between options. */
@Composable
private fun <T> Segmented(options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
    val density = LocalDensity.current
    var w by remember { mutableIntStateOf(0) }
    val index = options.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val inner = 4.dp
    val innerPx = with(density) { (inner * 2).roundToPx() }
    val seg = with(density) { ((w - innerPx).coerceAtLeast(0) / options.size).toDp() }
    val indicatorX = remember { Animatable(0f) }
    var initialized by remember { mutableStateOf(false) }
    LaunchedEffect(w, index) {
        if (w <= 0) return@LaunchedEffect
        val segPx = (w - innerPx).coerceAtLeast(0) / options.size.toFloat()
        val targetPx = segPx * index
        if (!initialized) {
            initialized = true
            indicatorX.snapTo(targetPx)
        } else {
            indicatorX.animateTo(targetPx, NfMotion.SpringSnappy)
        }
    }
    Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp)).background(Nf.Ink).border(1.dp, Nf.Line, RoundedCornerShape(14.dp)).onSizeChanged { w = it.width }.padding(inner)) {
        if (w > 0 && initialized) Box(Modifier.offset { IntOffset(kotlin.math.round(indicatorX.value).toInt(), 0) }.width(seg).fillMaxHeight().clip(RoundedCornerShape(11.dp)).background(Nf.Violet.copy(alpha = 0.24f)))
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, (v, label) ->
                val c by animateColorAsState(if (i == index) Nf.Text else Nf.TextDim, NfMotion.colorSpec(), label = "segc")
                Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(11.dp)).pressable(0.96f) { onPick(v) }, contentAlignment = Alignment.Center) {
                    Text(label, style = Type.Label.copy(fontSize = 12.5.sp), color = c, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    title: String,
    value: String,
    action: String,
    enabled: Boolean,
    actionIcon: ImageVector = Icons.Rounded.DeleteOutline,
    onClick: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).background(Nf.Ink), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Nf.TextDim, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text)
            Text(value, style = Type.Caption, color = Nf.TextMute)
        }
        Row(
            Modifier.clip(CircleShape).background(if (enabled) Nf.Red.copy(alpha = 0.12f) else Nf.Ink)
                .pressable(0.92f, enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(actionIcon, null, tint = if (enabled) Nf.Red else Nf.TextMute, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text(action, style = Type.Label, color = if (enabled) Nf.Red else Nf.TextMute)
        }
    }
}
