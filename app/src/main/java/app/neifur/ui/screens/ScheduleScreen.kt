@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.neifur.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import app.neifur.AnimeStub
import app.neifur.Container
import app.neifur.OpenAnime
import app.neifur.core.runCatchingCancellable
import app.neifur.core.userMessage
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.ListedTitle
import app.neifur.data.shikimori.Anime
import app.neifur.nfViewModel
import app.neifur.ui.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One scheduled ongoing release, resolved into the viewer's local timezone and matched against their lists. */
data class ScheduleItem(
    val malId: String,
    val seriesId: Long?,
    val title: String,
    val poster: String?,
    val nextEpisode: Int,
    val totalEpisodes: Int,
    val score: Double?,
    val year: Int?,
    val kind: String?,
    val airAt: ZonedDateTime,
    val status: ListStatus?,
) {
    val isMine: Boolean get() = status == ListStatus.Watching || status == ListStatus.Planned
    fun stub(): AnimeStub = AnimeStub(
        id = seriesId?.toString() ?: "mal:$malId",
        title = title,
        poster = poster,
        kind = kind,
        year = year,
        score = score,
    )
}

/** Groups ongoing Shikimori titles into the 7-day window [today..today+6], sorted by release time inside each day. */
internal fun buildWeeklySchedule(
    animes: List<Anime>,
    byMalId: Map<Long, ListedTitle>,
    zone: ZoneId,
    today: LocalDate,
): Map<LocalDate, List<ScheduleItem>> {
    val lastDay = today.plusDays(6)
    val grouped = LinkedHashMap<LocalDate, MutableList<ScheduleItem>>()
    for (d in 0L..6L) grouped[today.plusDays(d)] = mutableListOf()

    animes.forEach { a ->
        val iso = a.nextEpisodeAt ?: return@forEach
        val air = runCatching { OffsetDateTime.parse(iso).atZoneSameInstant(zone) }.getOrNull() ?: return@forEach
        val day = air.toLocalDate()
        if (day.isBefore(today) || day.isAfter(lastDay)) return@forEach
        val listed = a.id.toLongOrNull()?.let { byMalId[it] }
        val nextEp = (a.episodesAired + 1).coerceAtLeast(1)
        grouped[day]?.add(
            ScheduleItem(
                malId = a.id,
                seriesId = listed?.entry?.seriesId,
                title = listed?.series?.title ?: a.title,
                poster = listed?.series?.posterUrlSmall ?: listed?.series?.posterUrl ?: a.poster?.card,
                nextEpisode = nextEp,
                totalEpisodes = listed?.total ?: a.episodes,
                score = listed?.series?.score ?: a.score,
                year = listed?.series?.year?.takeIf { it > 0 } ?: a.year,
                kind = listed?.series?.type ?: a.kind,
                airAt = air,
                status = listed?.status,
            )
        )
    }
    return grouped.mapValues { (_, list) ->
        list.sortedWith(compareBy<ScheduleItem> { it.airAt.toInstant() }.thenByDescending { it.isMine })
    }
}

/** Human-friendly relative countdown for a scheduled release ("через 2 ч 15 мин", "вышла 30 мин назад"). */
internal fun formatRelativeAir(airAt: ZonedDateTime, now: ZonedDateTime): Pair<String, Boolean> {
    val mins = Duration.between(now, airAt).toMinutes()
    return when {
        mins <= -60 -> "вышла ${-mins / 60} ч назад" to true
        mins < 0 -> "вышла ${(-mins).coerceAtLeast(1)} мин назад" to true
        mins == 0L -> "выходит сейчас" to true
        mins < 60 -> "через $mins мин" to false
        mins < 24 * 60 -> {
            val h = mins / 60
            val m = mins % 60
            (if (m > 0) "через $h ч $m мин" else "через $h ч") to false
        }
        else -> {
            val d = (mins + 720) / (24 * 60)
            "через $d ${plural(d.toInt(), "день", "дня", "дней")}" to false
        }
    }
}

internal fun shortWeekday(day: DayOfWeek): String = when (day) {
    DayOfWeek.MONDAY -> "Пн"
    DayOfWeek.TUESDAY -> "Вт"
    DayOfWeek.WEDNESDAY -> "Ср"
    DayOfWeek.THURSDAY -> "Чт"
    DayOfWeek.FRIDAY -> "Пт"
    DayOfWeek.SATURDAY -> "Сб"
    DayOfWeek.SUNDAY -> "Вс"
}

private val RU = Locale.forLanguageTag("ru")
private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")
private val DATE_FMT = DateTimeFormatter.ofPattern("d MMMM", RU)
private val FULL_DAY_FMT = DateTimeFormatter.ofPattern("EEEE, d MMMM", RU)

@OptIn(kotlinx.coroutines.FlowPreview::class)
class ScheduleVm(private val c: Container) : ViewModel() {
    val lists = c.lists.state
    val state = MutableStateFlow<Load<List<Anime>>>(Load.Loading)
    var refreshing by mutableStateOf(false)
        private set
    var onlyMine by mutableStateOf(false)
        private set
    var selectedIdx by mutableIntStateOf(0)
    var refreshError by mutableStateOf<String?>(null)
        private set
    private var loadJob: kotlinx.coroutines.Job? = null

    init {
        viewModelScope.launch {
            c.prefs.scheduleOnlyMine.collect { onlyMine = it }
        }
        viewModelScope.launch {
            c.shikimori.cachedSchedule()?.takeIf { it.isNotEmpty() }?.let { state.value = Load.Ready(it) }
            lists.map { state ->
                state.titles.values.filter { it.airing && (it.status == ListStatus.Watching || it.status == ListStatus.Planned) }
                    .mapNotNull { it.series?.myAnimeListId?.takeIf { id -> id > 0 } }.toSet()
            }.distinctUntilChanged().debounce(250).collect { load() }
        }
        viewModelScope.launch {
            c.online.collect { if (it && (state.value is Load.Error || refreshError != null)) load() }
        }
    }

    fun updateOnlyMine(on: Boolean) {
        onlyMine = on
        viewModelScope.launch { c.prefs.setScheduleOnlyMine(on) }
    }

    fun load(pull: Boolean = false) {
        val force = pull || refreshing
        loadJob?.cancel()
        refreshing = (force && state.value is Load.Ready) || state.value is Load.Error
        refreshError = null
        loadJob = viewModelScope.launch {
            runCatchingCancellable {
                val extra = c.lists.state.value.titles.values
                    .filter { it.airing && (it.status == ListStatus.Watching || it.status == ListStatus.Planned) }
                    .mapNotNull { it.series?.myAnimeListId?.takeIf { id -> id > 0 } }
                c.shikimori.ongoingSchedule(extra, forceRefresh = force) {
                    refreshError = "Не всё расписание удалось обновить"
                }
            }.fold(
                { state.value = Load.Ready(it) },
                { if (state.value !is Load.Ready) state.value = Load.Error(it.userMessage()) else refreshError = it.userMessage() },
            )
            refreshing = false
        }
    }
}

@Composable
fun ScheduleScreen(open: OpenAnime, onBack: () -> Unit) {
    val vm = nfViewModel { ScheduleVm(it) }
    val load by vm.state.collectAsStateWithLifecycle()
    val lists by vm.lists.collectAsStateWithLifecycle()
    val zone = remember { ZoneId.systemDefault() }
    var now by remember { mutableStateOf(ZonedDateTime.now(zone)) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            now = ZonedDateTime.now(zone)
        }
    }
    LifecycleResumeEffect(Unit) {
        now = ZonedDateTime.now(zone)
        onPauseOrDispose {}
    }
    val today = remember(now) { now.toLocalDate() }
    val days = remember(today) { (0L..6L).map { today.plusDays(it) } }
    val layout = rememberScreenLayout()
    val padH = layout.horizontalPadding
    val pagerState = rememberPagerState(initialPage = vm.selectedIdx.coerceIn(0, days.lastIndex)) { days.size }
    val stripState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (vm.selectedIdx != page) vm.selectedIdx = page
        }
    }
    LaunchedEffect(pagerState, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (!pagerState.isScrollInProgress && pagerState.currentPageOffsetFraction != 0f) {
                pagerState.scrollToPage(pagerState.currentPage)
            }
        }
    }
    LaunchedEffect(pagerState.isScrollInProgress) {
        if (!pagerState.isScrollInProgress && pagerState.currentPageOffsetFraction != 0f) {
            pagerState.scrollToPage(pagerState.currentPage)
        }
    }
    val activeIdx = pagerState.targetPage.coerceIn(0, days.lastIndex)
    var lastStripIdx by rememberSaveable { mutableIntStateOf(activeIdx) }
    LaunchedEffect(activeIdx) {
        if (lastStripIdx != activeIdx) {
            lastStripIdx = activeIdx
            stripState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0))
        }
    }

    val byMalId = remember(lists.titles) {
        lists.titles.values.mapNotNull { t ->
            val mal = t.series?.myAnimeListId?.takeIf { it > 0 } ?: return@mapNotNull null
            mal to t
        }.toMap()
    }
    val raw = (load as? Load.Ready)?.value
    val schedule = remember(raw, byMalId, today) {
        raw?.let { buildWeeklySchedule(it, byMalId, zone, today) } ?: emptyMap()
    }
    val hasAnyMine = remember(schedule) { schedule.values.any { list -> list.any { it.isMine } } }
    var quick by remember { mutableStateOf<ScheduleItem?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) { if (notice != null) { kotlinx.coroutines.delay(2800); notice = null } }

    val colorSpec = remember { NfMotion.colorSpec<Color>() }
    val dayBgOn = Nf.Violet.copy(alpha = 0.20f).compositeOver(Nf.Surface)
    val dayBgOff = Nf.Surface.compositeOver(Nf.Ink)
    val dayBrOn = Nf.Violet.copy(alpha = 0.62f).compositeOver(Nf.Surface)
    val dayBrOff = Nf.Line.compositeOver(Nf.Ink)
    val mineBgOn = Nf.Mint.copy(alpha = 0.16f).compositeOver(Nf.Surface)
    val mineBgOff = Nf.Surface.compositeOver(Nf.Ink)
    val mineBrOn = Nf.Mint.copy(alpha = 0.55f).compositeOver(Nf.Surface)
    val mineBrOff = Nf.Line.compositeOver(Nf.Ink)

    Box(Modifier.fillMaxSize().background(Nf.Ink).statusBarsPadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxSize()) {
        NfTopBar(
            title = "Расписание",
            subtitle = "Онгоинги на неделю по вашему времени",
            onBack = onBack,
            horizontalPadding = padH,
            trailing = {
                AnimatedVisibility(
                    hasAnyMine,
                    enter = fadeIn(NfMotion.quickSpec()) + scaleIn(NfMotion.quickSpec(), initialScale = 0.85f) + expandHorizontally(NfMotion.sizeSpec()),
                    exit = fadeOut(NfMotion.quickSpec()) + scaleOut(NfMotion.quickSpec(), targetScale = 0.85f) + shrinkHorizontally(NfMotion.sizeSpec()),
                ) {
                    val on = vm.onlyMine
                    val bg by animateColorAsState(if (on) mineBgOn else mineBgOff, colorSpec, label = "mbg")
                    val br by animateColorAsState(if (on) mineBrOn else mineBrOff, colorSpec, label = "mbr")
                    val mineTint by animateColorAsState(if (on) Nf.Mint else Nf.TextDim, colorSpec, label = "mt")
                    Row(
                        Modifier.height(36.dp).clip(CircleShape).background(bg).border(1.dp, br, CircleShape)
                            .pressable(0.92f) { vm.updateOnlyMine(!vm.onlyMine) }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Bookmark, null, tint = mineTint, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Мои", style = Type.Label, color = mineTint)
                    }
                }
            },
        )

        // 7-day calendar strip
        LazyRow(
            state = stripState,
            contentPadding = PaddingValues(horizontal = padH),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
        ) {
            itemsIndexed(days) { i, day ->
                val on = i == activeIdx
                val dayItems = schedule[day].orEmpty().let { l -> if (vm.onlyMine) l.filter { it.isMine } else l }
                val hasMine = dayItems.any { it.isMine }
                val bg by animateColorAsState(if (on) dayBgOn else dayBgOff, colorSpec, label = "dbg")
                val br by animateColorAsState(if (on) dayBrOn else dayBrOff, colorSpec, label = "dbr")
                val labelColor by animateColorAsState(if (on) Nf.Violet else Nf.TextMute, colorSpec, label = "dlbl")
                val numColor by animateColorAsState(if (on) Nf.Text else Nf.TextDim, colorSpec, label = "dnum")
                val targetDot = when {
                    hasMine -> Nf.Mint
                    dayItems.isNotEmpty() -> if (on) Nf.Violet else Nf.TextMute.copy(alpha = 0.45f)
                    else -> Color.Transparent
                }
                val dotColor by animateColorAsState(targetDot, colorSpec, label = "ddot")
                Column(
                    Modifier.width(54.dp).height(68.dp).clip(RoundedCornerShape(18.dp)).background(bg)
                        .border(1.dp, br, RoundedCornerShape(18.dp)).pressable(0.92f) {
                            vm.selectedIdx = i
                            scope.launch {
                                pagerState.animateScrollToPage(i, animationSpec = tween(NfMotion.Medium, easing = NfMotion.EaseEmphasized))
                            }
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        if (i == 0) "Сег" else shortWeekday(day.dayOfWeek),
                        style = Type.Caption.copy(fontSize = 11.sp),
                        color = labelColor,
                    )
                    Text(
                        day.dayOfMonth.toString(),
                        style = Type.Title.copy(fontSize = 17.sp),
                        color = numColor,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    Spacer(Modifier.height(5.dp))
                    Box(Modifier.size(5.dp).clip(CircleShape).background(dotColor))
                }
            }
        }

        when (val f = load) {
            Load.Loading -> Column(Modifier.padding(horizontal = padH), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(5) { Box(Modifier.fillMaxWidth().height(92.dp).clip(RoundedCornerShape(20.dp)).shimmer()) }
            }
            is Load.Error -> NfPullToRefreshBox(
                isRefreshing = vm.refreshing,
                onRefresh = { vm.load(pull = true) },
                indicatorTopPadding = 8.dp,
                modifier = Modifier.weight(1f),
            ) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = navBarBottomPadding(24.dp)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    EmptyState("Не получилось загрузить расписание", f.message, Icons.Rounded.WifiOff, action = "Повторить", onAction = vm::load)
                }
            }
            is Load.Ready -> {
                NfPullToRefreshBox(
                    isRefreshing = vm.refreshing,
                    refreshError = vm.refreshError,
                    onRefresh = { vm.load(pull = true) },
                    indicatorTopPadding = 8.dp,
                    modifier = Modifier.weight(1f),
                ) {
                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        modifier = Modifier.fillMaxSize(),
                    ) { idx ->
                        val day = days[idx]
                        val dayList = schedule[day].orEmpty().let { l -> if (vm.onlyMine) l.filter { it.isMine } else l }
                        val heading = when (idx) {
                            0 -> "Сегодня, ${day.format(DATE_FMT)}"
                            1 -> "Завтра, ${day.format(DATE_FMT)}"
                            else -> day.format(FULL_DAY_FMT).replaceFirstChar { it.uppercase() }
                        }
                        if (dayList.isEmpty()) {
                            Column(
                                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                                    .padding(top = 56.dp, start = padH, end = padH, bottom = navBarBottomPadding(24.dp)),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(Modifier.size(62.dp).clip(CircleShape).background(Nf.Surface), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.EventBusy, null, tint = Nf.TextMute, modifier = Modifier.size(28.dp))
                                }
                                Text(heading, style = Type.Title, color = Nf.Text, modifier = Modifier.padding(top = 16.dp))
                                Text(
                                    if (vm.onlyMine) "В этот день нет серий из ваших списков" else "На этот день нет запланированных серий",
                                    style = Type.Body, color = Nf.TextDim, modifier = Modifier.padding(top = 6.dp),
                                )
                                if (vm.onlyMine && hasAnyMine) {
                                    val nearestIdx = remember(idx, days, schedule) {
                                        (1 until days.size).map { (idx + it) % days.size }
                                            .firstOrNull { dIdx -> schedule[days[dIdx]].orEmpty().any { it.isMine } }
                                    }
                                    if (nearestIdx != null) {
                                        val targetLabel = when (nearestIdx) {
                                            0 -> "Сегодня"
                                            1 -> "Завтра"
                                            else -> days[nearestIdx].format(DATE_FMT)
                                        }
                                        Spacer(Modifier.height(16.dp))
                                        Row(
                                            Modifier.clip(CircleShape).background(Nf.Mint.copy(alpha = 0.14f))
                                                .border(1.dp, Nf.Mint.copy(alpha = 0.4f), CircleShape)
                                                .pressable(0.94f) { scope.launch { pagerState.animateScrollToPage(nearestIdx) } }
                                                .padding(horizontal = 16.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(Icons.Rounded.Bookmark, null, tint = Nf.Mint, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(7.dp))
                                            Text("Ближайший: $targetLabel", style = Type.Label, color = Nf.Mint)
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(start = padH, end = padH, bottom = navBarBottomPadding(32.dp)),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                item(key = "day-head") {
                                    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(heading, style = Type.Section, color = Nf.Text, modifier = Modifier.weight(1f))
                                        Text(
                                            "${dayList.size} ${plural(dayList.size, "серия", "серии", "серий")}",
                                            style = Type.Caption, color = Nf.TextMute,
                                        )
                                    }
                                }
                                items(dayList, key = { it.malId }) { item ->
                                    ScheduleCard(
                                        item = item,
                                        now = now,
                                        modifier = Modifier.animateItem(),
                                        onLongClick = { quick = item },
                                    ) { open(item.stub(), "schedule") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

        NfToast(
            message = notice,
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 20.dp).padding(bottom = navBarBottomPadding(16.dp)),
        )
    }

    quick?.let { item ->
        QuickAnimeSheet(
            stub = item.stub(),
            onDismiss = { quick = null },
            onOpen = { open(item.stub(), "schedule") },
            onNotice = { notice = it },
        )
    }
}

@Composable
private fun ScheduleCard(
    item: ScheduleItem,
    now: ZonedDateTime,
    modifier: Modifier = Modifier,
    onLongClick: () -> Unit = {},
    onClick: () -> Unit,
) {
    val border = when (item.status) {
        ListStatus.Watching -> Nf.Mint.copy(alpha = 0.35f)
        ListStatus.Planned -> Nf.Violet.copy(alpha = 0.3f)
        else -> Color(0x0DFFFFFF)
    }
    val (rel, aired) = formatRelativeAir(item.airAt, now)
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Nf.Surface)
            .border(1.dp, border, RoundedCornerShape(20.dp)).pressable(0.98f, onLongClick = onLongClick, onClick = onClick)
            .padding(11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val posterShape = RoundedCornerShape(12.dp)
        PosterImage(
            item.poster,
            Modifier.sharedPoster("poster/schedule/${item.stub().id}", posterShape).width(56.dp).aspectRatio(0.7f).clip(posterShape),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = Type.Title.copy(fontSize = 15.sp), color = Nf.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val epLabel = if (item.totalEpisodes > 0) "${item.nextEpisode} из ${item.totalEpisodes} эп." else "${item.nextEpisode} серия"
                Text(epLabel, style = Type.Caption, color = Nf.TextDim, maxLines = 1)
                if (item.status == ListStatus.Watching || item.status == ListStatus.Planned) {
                    val c = statusColor(item.status)
                    Text(
                        item.status.title, style = Type.Caption.copy(fontSize = 10.5.sp), color = c, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(c.copy(alpha = 0.14f)).padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(rel, style = Type.Caption, color = if (aired) Nf.Mint else Nf.Violet, maxLines = 1)
                formatScore(item.score)?.let { s ->
                    Text("  ·  ", style = Type.Caption, color = Nf.TextMute)
                    Icon(Icons.Rounded.Star, null, tint = Nf.Amber, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(2.dp))
                    Text(s, style = Type.Caption, color = Nf.TextDim)
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(
            Modifier.clip(RoundedCornerShape(13.dp)).background(Nf.Ink).border(1.dp, Nf.Line, RoundedCornerShape(13.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(item.airAt.format(TIME_FMT), style = Type.Title.copy(fontSize = 14.5.sp), color = if (aired) Nf.Mint else Nf.Text)
        }
    }
}
