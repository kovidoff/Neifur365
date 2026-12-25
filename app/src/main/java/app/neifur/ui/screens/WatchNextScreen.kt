package app.neifur.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.neifur.AnimeStub
import app.neifur.Container
import app.neifur.OpenAnime
import app.neifur.core.runCatchingCancellable
import app.neifur.core.userMessage
import app.neifur.data.a365.*
import app.neifur.container
import app.neifur.nfViewModel
import app.neifur.ui.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal data class WatchPages(
    val rows: List<WatchNextItem> = emptyList(),
    val offset: Int = 0,
    val end: Boolean = false,
) {
    fun append(page: List<WatchNextItem>): WatchPages {
        val merged = (rows + page).distinctBy { it.series.id }
        return WatchPages(merged, offset + page.size, page.size < WATCH_NEXT_PAGE || merged.size == rows.size)
    }

    fun canLoad(planned: Boolean) = !end && (planned || rows.none { it.listStatus == ListStatus.Planned })
}

private class WatchNextVm(c: Container) : PlaybackVm(c) {
    var pages by mutableStateOf(WatchPages())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var refreshing by mutableStateOf(false)
        private set

    init {
        val cached = watchNext.value
        if (cached.isNotEmpty()) pages = pages.append(cached) else load()
    }

    fun retry() = load(refreshing)

    fun load(reset: Boolean = false) {
        if (loading) return
        val owner = c.account.profile?.id ?: return
        val gen = c.account.generation
        val before = if (reset) WatchPages() else pages
        loading = true
        error = null
        refreshing = reset
        viewModelScope.launch {
            val result = runCatchingCancellable { c.a365.watchNext(WATCH_NEXT_PAGE, before.offset) }
            if (owner == c.account.profile?.id && gen == c.account.generation) {
                result.onSuccess { pages = before.append(it) }.onFailure { error = it.userMessage() }
            }
            loading = false
        }
    }
}

@Composable
fun WatchNextScreen(open: OpenAnime, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val owner by ctx.container.account.state.collectAsStateWithLifecycle()
    if (owner == AccountState.Unknown) return
    val id = (owner as? AccountState.SignedIn)?.profile?.id
    if (id == null) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val vm = nfViewModel(key = "watch-next-$id") { WatchNextVm(it) }
    val lists by vm.lists.collectAsStateWithLifecycle()
    val picks by vm.picks.collectAsStateWithLifecycle()
    val downloads by vm.downloads.collectAsStateWithLifecycle()
    val offline = remember(downloads.items) { downloads.items.mapTo(hashSetOf()) { it.animeId } }
    val layout = rememberScreenLayout()
    val pad = layout.horizontalPadding
    var planned by rememberSaveable(id) { mutableStateOf(false) }
    var quick by remember { mutableStateOf<Pair<AnimeStub, Series?>?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(notice) { if (notice != null) { delay(2800); notice = null } }
    val watchingGrid = rememberLazyGridState()
    val allGrid = rememberLazyGridState()
    val grid = if (planned) allGrid else watchingGrid
    val rows = remember(vm.pages, planned, lists.titles, lists.loaded) {
        vm.pages.rows.filter { item ->
            val status = if (lists.loaded) lists.titles[item.series.id]?.status else item.listStatus
            status == ListStatus.Watching && item.listStatus == ListStatus.Watching ||
                planned && status in listOf(ListStatus.Planned, ListStatus.Watching)
        }
    }
    val more = vm.pages.canLoad(planned)
    val nearEnd by remember(grid, rows.size) {
        derivedStateOf { (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1) >= rows.size - 8 }
    }
    LaunchedEffect(nearEnd, vm.pages.offset, planned, more, vm.loading, vm.error) {
        if (nearEnd && more && vm.error == null && !vm.loading) vm.load()
    }

    Box(Modifier.fillMaxSize().background(Nf.Ink)) {
        Column(Modifier.fillMaxSize()) {
            NfTopBar("Серии к просмотру", onBack = onBack)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = pad),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("Смотрю", selected = !planned) { planned = false }
                Pill("Включая запланированное", selected = planned) { planned = true }
            }
            NfPullToRefreshBox(
                vm.loading && rows.isNotEmpty() && vm.refreshing, { vm.load(reset = true) }, Modifier.weight(1f),
                refreshError = vm.error.takeIf { vm.refreshing && rows.isNotEmpty() },
                errorBottomPadding = navBarBottomPadding(12.dp),
            ) {
                if (rows.isEmpty()) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        when {
                            vm.loading -> CircularProgressIndicator(color = Nf.Violet)
                            vm.error != null -> EmptyState("Серии не загрузились", vm.error.orEmpty(), Icons.Rounded.WifiOff,
                                action = "Повторить", onAction = vm::retry)
                            else -> EmptyState("Пока всё просмотрено", "Новые серии появятся здесь", Icons.Rounded.CheckCircle)
                        }
                    }
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(layout.posterColumns),
                        state = grid, modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                        contentPadding = PaddingValues(start = pad, end = pad, top = 18.dp, bottom = navBarBottomPadding()),
                    ) {
                        items(rows, key = { it.series.id }) { item ->
                            WatchNextCard(
                                item, lists.titles[item.series.id]?.series, picks, offline, vm.quickPlayBusyId,
                                open, modifier = Modifier.fillMaxWidth(), origin = "watch-all",
                                onQuickPlay = { episode, stub ->
                                    vm.quickPlay(ctx, stub, episode.episode.number, episode.episode.id) { open(stub, "watch-all") }
                                },
                                onLongPress = { stub, series -> quick = stub to series },
                            )
                        }
                        if (!vm.refreshing && (vm.loading || vm.error != null)) item(span = { GridItemSpan(maxLineSpan) }) {
                            val error = vm.error
                            if (error != null) InlineRetryBanner(error, vm::retry)
                            else Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(Modifier.size(24.dp), color = Nf.Violet, strokeWidth = 2.dp)
                            }
                        }
                    }
                }
            }
        }
        NfToast(
            notice,
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = pad).padding(bottom = navBarBottomPadding(12.dp)),
        )
    }

    quick?.let { (stub, series) ->
        QuickAnimeSheet(
            stub = stub,
            series = series,
            onDismiss = { quick = null },
            onOpen = { open(stub, "watch-all") },
            onNotice = { notice = it },
        )
    }
}
