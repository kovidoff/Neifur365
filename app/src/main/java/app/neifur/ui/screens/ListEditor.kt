@file:OptIn(ExperimentalMaterial3Api::class)

package app.neifur.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.neifur.data.a365.ListRecord
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.scoreLabel
import app.neifur.ui.Nf
import app.neifur.ui.NfBottomSheet
import app.neifur.ui.NfMotion
import app.neifur.ui.Type
import app.neifur.ui.pressable
import app.neifur.ui.rememberNfHaptics
import kotlinx.coroutines.delay

/** One colour per list, used on chips, bookmarks and the editor. */
fun statusColor(s: ListStatus?): Color = when (s) {
    ListStatus.Watching -> Nf.Mint
    ListStatus.Planned -> Nf.Purple
    ListStatus.Completed -> Color(0xFF6FB7FF)
    ListStatus.OnHold -> Nf.Amber
    ListStatus.Dropped -> Nf.Red
    null -> Nf.DefaultTextMute
}

fun statusIcon(s: ListStatus?): ImageVector = when (s) {
    ListStatus.Watching -> Icons.Rounded.PlayCircle
    ListStatus.Planned -> Icons.Rounded.Event
    ListStatus.Completed -> Icons.Rounded.CheckCircle
    ListStatus.OnHold -> Icons.Rounded.PauseCircle
    ListStatus.Dropped -> Icons.Rounded.DoNotDisturbOn
    null -> Icons.Rounded.Event
}

/** The order lists are shown in: what you're watching first, as on the site. */
val ListOrder = listOf(ListStatus.Watching, ListStatus.Planned, ListStatus.Completed, ListStatus.OnHold, ListStatus.Dropped)

/**
 * A title's place in the viewer's Anime 365 lists: which list, how many episodes are watched, and the score.
 * Stepper taps debounce locally (350 ms) and flush immediately on dismissal or direct entry.
 */
@Composable
fun ListEditor(
    title: String,
    record: ListRecord?,
    total: Int?,
    aired: Int?,
    isMovie: Boolean,
    airing: Boolean = false,
    onDismiss: () -> Unit,
    onChange: (ListStatus?, Int, Int?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    NfBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) { dismissSheet ->
        ListEditorContent(
            title = title,
            record = record,
            total = total,
            aired = aired,
            isMovie = isMovie,
            airing = airing,
            onDismissAnimated = dismissSheet,
            onChange = onChange,
        )
    }
}

@Composable
internal fun ListEditorContent(
    title: String,
    record: ListRecord?,
    total: Int?,
    aired: Int?,
    isMovie: Boolean,
    airing: Boolean = false,
    onDismissAnimated: () -> Unit,
    onChange: (ListStatus?, Int, Int?) -> Unit,
) {
    val haptics = rememberNfHaptics()
    val status = record?.status
    val watched = record?.watched ?: 0
    val score = record?.score
    // Ongoing titles cap at episodes aired so far when known; completed/unknown cap at total.
    val cap = if (airing) (aired ?: total) else (total ?: aired)

    var localWatched by remember { mutableIntStateOf(watched) }
    var pendingWatchedFlush by remember { mutableStateOf(false) }
    var editingEp by remember { mutableStateOf(false) }
    var epDraft by remember { mutableStateOf(TextFieldValue(watched.toString(), TextRange(watched.toString().length))) }
    val scrollState = rememberScrollState()
    val epFocus = remember { FocusRequester() }
    val epBringIntoView = remember { BringIntoViewRequester() }
    var closing by remember { mutableStateOf(false) }
    var shownStatus by remember { mutableStateOf(status) }
    if (!closing) shownStatus = status

    LaunchedEffect(watched) {
        if (!pendingWatchedFlush) {
            localWatched = watched
            if (!editingEp) {
                val s = watched.toString()
                epDraft = TextFieldValue(s, TextRange(s.length))
            }
        }
    }
    val latestLocalWatched by rememberUpdatedState(localWatched)
    val latestPendingFlush by rememberUpdatedState(pendingWatchedFlush)
    val latestClosing by rememberUpdatedState(closing)
    val latestStatus by rememberUpdatedState(status)
    val latestScore by rememberUpdatedState(score)
    val latestAiring by rememberUpdatedState(airing)
    val latestTotal by rememberUpdatedState(total)
    val latestOnChange by rememberUpdatedState(onChange)

    DisposableEffect(Unit) {
        onDispose {
            if (latestPendingFlush && !latestClosing) {
                val tot = latestTotal
                val done = !latestAiring && tot != null && tot > 0 && latestLocalWatched >= tot && latestStatus != ListStatus.Completed
                latestOnChange(if (done) ListStatus.Completed else latestStatus, latestLocalWatched, latestScore)
            }
        }
    }

    LaunchedEffect(localWatched, pendingWatchedFlush) {
        if (!pendingWatchedFlush) return@LaunchedEffect
        delay(350L)
        pendingWatchedFlush = false
        val done = !airing && total != null && total > 0 && localWatched >= total && status != ListStatus.Completed
        onChange(if (done) ListStatus.Completed else status, localWatched, score)
    }
    LaunchedEffect(editingEp) {
        if (editingEp) {
            epFocus.requestFocus()
            delay(120)
            epBringIntoView.bringIntoView()
        }
    }

    fun commitNow(
        nextStatus: ListStatus? = status,
        nextWatched: Int = localWatched,
        nextScore: Int? = score,
    ) {
        val autoDone = pendingWatchedFlush && nextStatus == status &&
            !airing && total != null && total > 0 && nextWatched >= total && status != ListStatus.Completed
        pendingWatchedFlush = false
        onChange(if (autoDone) ListStatus.Completed else nextStatus, nextWatched, nextScore)
    }

    fun commitEpDraft() {
        val maxVal = cap ?: 9999
        val parsed = epDraft.text.toIntOrNull()?.coerceIn(0, maxVal)
        editingEp = false
        if (parsed != null) {
            localWatched = parsed
            val s = parsed.toString()
            epDraft = TextFieldValue(s, TextRange(s.length))
            val done = !airing && total != null && total > 0 && parsed >= total && status != ListStatus.Completed
            commitNow(nextStatus = if (done) ListStatus.Completed else status, nextWatched = parsed)
        } else {
            val s = localWatched.toString()
            epDraft = TextFieldValue(s, TextRange(s.length))
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(scrollState)
            .padding(bottom = 18.dp),
    ) {
        Column(Modifier.padding(horizontal = 22.dp)) {
            Text(if (shownStatus == null) "Добавить в список" else "Мой список", style = Type.Display, color = Nf.Text)
            Text(title, style = Type.Caption, color = Nf.TextMute, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
        }

        StatusTileGrid(
            selected = shownStatus,
            modifier = Modifier.padding(horizontal = 16.dp).padding(top = 16.dp),
        ) { s ->
            if (closing || s == status) return@StatusTileGrid
            haptics.tick()
            val w = quickWatchedFor(s, localWatched, total, aired, isMovie)
            localWatched = w
            val ws = w.toString()
            epDraft = TextFieldValue(ws, TextRange(ws.length))
            editingEp = false
            commitNow(nextStatus = s, nextWatched = w)
        }

        AnimatedVisibility(shownStatus != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column {
                if (!isMovie) {
                    Label("Просмотрено серий")
                    Row(
                        Modifier
                            .bringIntoViewRequester(epBringIntoView)
                            .padding(horizontal = 22.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Stepper(Icons.Rounded.Remove, "Меньше", enabled = localWatched > 0) {
                            haptics.tick()
                            editingEp = false
                            localWatched = (localWatched - 1).coerceAtLeast(0)
                            val ws = localWatched.toString()
                            epDraft = TextFieldValue(ws, TextRange(ws.length))
                            pendingWatchedFlush = true
                        }
                        if (editingEp) {
                            Row(
                                Modifier.weight(1f).padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .widthIn(min = 68.dp, max = 96.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(Nf.Ink)
                                        .border(1.dp, Nf.Violet.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    BasicTextField(
                                        value = epDraft,
                                        onValueChange = { raw ->
                                            val digits = raw.text.filter(Char::isDigit).take(4)
                                            epDraft = raw.copy(text = digits, selection = TextRange(raw.selection.end.coerceAtMost(digits.length)))
                                        },
                                        singleLine = true,
                                        textStyle = Type.Title.copy(fontSize = 22.sp, color = Nf.Text, textAlign = TextAlign.Center),
                                        cursorBrush = SolidColor(Nf.Violet),
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                                        keyboardActions = KeyboardActions(onDone = { commitEpDraft() }),
                                        modifier = Modifier.fillMaxWidth().focusRequester(epFocus),
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Nf.Mint.copy(alpha = 0.16f))
                                        .border(1.dp, Nf.Mint.copy(alpha = 0.5f), CircleShape)
                                        .pressable(0.9f) { haptics.confirm(); commitEpDraft() },
                                    contentAlignment = Alignment.Center,
                                ) { Icon(Icons.Rounded.Check, "Готово", tint = Nf.Mint, modifier = Modifier.size(18.dp)) }
                            }
                        } else {
                            // Tap the counter to type an exact episode number on long series.
                            Row(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        val ws = localWatched.toString()
                                        epDraft = TextFieldValue(ws, TextRange(0, ws.length))
                                        editingEp = true
                                    }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "$localWatched", style = Type.Title.copy(fontSize = 30.sp, lineHeight = 34.sp),
                                    color = statusColor(shownStatus), modifier = Modifier.alignByBaseline(),
                                )
                                Text(
                                    when {
                                        total != null -> "из $total"
                                        aired != null -> "из $aired вышедших"
                                        else -> "из ?"
                                    },
                                    style = Type.Title.copy(fontSize = 16.sp), color = Nf.TextMute,
                                    modifier = Modifier.alignByBaseline().padding(start = 8.dp),
                                )
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = "Ввести серию",
                                    tint = Nf.TextMute.copy(alpha = 0.6f),
                                    modifier = Modifier.padding(start = 6.dp).size(14.dp),
                                )
                            }
                        }
                        Stepper(Icons.Rounded.Add, "Больше", enabled = cap == null || localWatched < cap) {
                            haptics.tick()
                            editingEp = false
                            val maxVal = cap ?: 9999
                            localWatched = (localWatched + 1).coerceAtMost(maxVal)
                            val ws = localWatched.toString()
                            epDraft = TextFieldValue(ws, TextRange(ws.length))
                            pendingWatchedFlush = true
                        }
                    }
                }

                Label("Оценка")
                val scroll = rememberLazyListState(initialFirstVisibleItemIndex = ((score ?: 8) - 3).coerceAtLeast(0))
                LazyRow(state = scroll, contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items((1..10).toList()) { n ->
                        val on = n == score
                        val bg by animateColorAsState(if (on) Nf.Amber.copy(alpha = 0.2f) else Nf.SurfaceHi, NfMotion.colorSpec(), label = "sc")
                        Box(
                            Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(bg)
                                .border(1.dp, if (on) Nf.Amber.copy(alpha = 0.7f) else Color.Transparent, RoundedCornerShape(14.dp))
                                .pressable(0.9f) {
                                    haptics.tick()
                                    commitNow(nextScore = if (on) null else n)
                                },
                            contentAlignment = Alignment.Center,
                        ) { Text("$n", style = Type.Title, color = if (on) Nf.Amber else Nf.Text) }
                    }
                }
                Text(
                    if (score != null) "★ $score — ${scoreLabel(score)}" else "Нажмите, чтобы оценить",
                    style = Type.Label, color = if (score != null) Nf.Amber else Nf.TextMute,
                    modifier = Modifier.padding(horizontal = 22.dp).padding(top = 10.dp),
                )

                Row(
                    Modifier.padding(horizontal = 16.dp).padding(top = 18.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .pressable(0.97f) {
                            if (closing) return@pressable
                            closing = true
                            haptics.confirm()
                            pendingWatchedFlush = false
                            onChange(null, 0, null)
                            onDismissAnimated()
                        }.padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.DeleteOutline, null, tint = Nf.Red, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("Убрать из списков", style = Type.Title.copy(fontSize = 15.sp), color = Nf.Red)
                }
            }
        }
        Text(
            "Синхронизируется с Anime 365", style = Type.Caption, color = Nf.TextMute,
            modifier = Modifier.padding(horizontal = 22.dp).padding(top = 12.dp),
        )
    }
}

@Composable
internal fun StatusTileGrid(
    selected: ListStatus?,
    modifier: Modifier = Modifier,
    onSelect: (ListStatus) -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ListOrder.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { s ->
                    StatusTile(s, s == selected, Modifier.weight(1f)) { onSelect(s) }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StatusTile(s: ListStatus, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = statusColor(s)
    val bg by animateColorAsState(if (on) c.copy(alpha = 0.18f) else Nf.SurfaceHi, NfMotion.colorSpec(), label = "st")
    val br by animateColorAsState(if (on) c.copy(alpha = 0.65f) else Color.Transparent, NfMotion.colorSpec(), label = "stb")
    Row(
        modifier.height(52.dp).clip(RoundedCornerShape(16.dp)).background(bg).border(1.dp, br, RoundedCornerShape(16.dp))
            .pressable(0.96f, onClick = onClick).padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(statusIcon(s), null, tint = if (on) c else Nf.TextDim, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(s.title, style = Type.Label.copy(fontSize = 14.sp), color = if (on) Nf.Text else Nf.TextDim, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Label(text: String) =
    Text(text.uppercase(), style = Type.Overline, color = Nf.TextMute, modifier = Modifier.padding(start = 22.dp, top = 22.dp, bottom = 10.dp))

@Composable
private fun Stepper(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp).clip(CircleShape).background(if (enabled) Nf.SurfaceHi else Nf.Surface)
            .border(1.dp, Nf.Line, CircleShape).pressable(0.9f, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = if (enabled) Nf.Text else Nf.TextMute, modifier = Modifier.size(22.dp)) }
}
