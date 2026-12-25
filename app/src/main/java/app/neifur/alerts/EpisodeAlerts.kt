package app.neifur.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.neifur.Container
import app.neifur.AppActivity
import app.neifur.R
import app.neifur.container
import app.neifur.core.runCatchingCancellable
import app.neifur.data.AlertCursor
import app.neifur.data.a365.AccountState
import app.neifur.data.a365.ListEntry
import app.neifur.data.a365.ListStatus
import app.neifur.data.a365.Picker
import app.neifur.data.a365.Series
import app.neifur.data.a365.Translation
import app.neifur.data.a365.TranslationKind
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

internal fun <T> mergeSeenMarks(
    baselineSeen: Map<Long, T>,
    alertSeen: Map<Long, T>,
    postedSeriesIds: Set<Long>,
    followedIds: Set<Long>,
): Map<Long, T> {
    val merged = HashMap<Long, T>(baselineSeen.size + alertSeen.size)
    baselineSeen.forEach { (id, ep) -> if (id in followedIds) merged[id] = ep }
    alertSeen.forEach { (id, ep) ->
        if (id in followedIds && id in postedSeriesIds) {
            merged[id] = ep
        }
    }
    return merged
}

internal fun shouldCheckSeries(entry: ListEntry, card: Series?, knownSeen: Int?): Boolean {
    if (card?.airing == true) return true
    val total = card?.numberOfEpisodes?.takeIf { it > 0 } ?: entry.total?.takeIf { it > 0 }
    if (knownSeen == null) {
        // Finished airing in Japan while dubs/subs catch up: seed or check when user still hasn't finished.
        return total != null && entry.watched < total
    }
    if (total == null) return false
    return knownSeen < total && entry.watched < total
}

/** A new episode (or several) of a followed title, ready to be shown. */
data class EpisodeAlert(
    val series: Series,
    val numbers: List<Int>,
    /** The translation to name: the viewer's own studio when it has the episode, otherwise what would play. */
    val translation: Translation?,
    /** The viewer chose a studio for this title and it hasn't put the episode out yet. */
    val waitingFor: String?,
)

/**
 * New-episode notifications. About once an hour (with a network) the viewer's "Смотрю" on Anime 365 is checked:
 * a title whose newest episode is past the last one we told about, and past what the viewer has watched, gets a
 * notification with its poster, the episode and the studio. The first look at a title only remembers where it is,
 * so turning this on never floods the shade with episodes the viewer already knows about.
 */
object EpisodeAlerts {
    const val CHANNEL = "new_episodes"
    private const val GROUP = "app.neifur.NEW_EPISODES"
    private const val SUMMARY_ID = 365
    private const val WORK = "new-episodes"
    internal const val WORK_NOW = "new-episodes-now"
    const val EXTRA_SERIES = "open_series"
    private val checkMutex = Mutex()

    private fun notifId(seriesId: Long): Int = 10_000 + (seriesId % 1_000_000L).toInt()

    fun schedule(ctx: Context, on: Boolean) {
        val wm = WorkManager.getInstance(ctx)
        if (!on) { wm.cancelUniqueWork(WORK); return }
        val req = PeriodicWorkRequestBuilder<NewEpisodesWorker>(1, TimeUnit.HOURS, 20, TimeUnit.MINUTES)
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** A check right away: on turning notifications on (it sets where each title is) and from Settings. */
    fun checkNow(ctx: Context, demo: Boolean = false) {
        val req = OneTimeWorkRequestBuilder<NewEpisodesWorker>()
            .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
            .setInputData(workDataOf("demo" to demo))
            .build()
        val uniqueWork = if (demo) "${WORK_NOW}_demo" else WORK_NOW
        WorkManager.getInstance(ctx).enqueueUniqueWork(uniqueWork, ExistingWorkPolicy.REPLACE, req)
    }

    fun permitted(ctx: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    private fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Новые серии", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Когда у тайтлов из «Смотрю» выходит серия"
            }
        )
    }

    /**
     * Looks for new episodes. [demo] (debug builds) pretends the newest episode of every followed title is new,
     * to see the notifications without waiting for a release.
     */
    suspend fun check(c: Container, demo: Boolean = false): List<EpisodeAlert> =
        checkInternal(c, demo, post = null)

    suspend fun checkAndShow(ctx: Context, c: Container, demo: Boolean = false): List<EpisodeAlert> =
        checkInternal(c, demo) { alerts, ownerId, ownerGen ->
            if (c.account.profile?.id != ownerId || c.account.generation != ownerGen) return@checkInternal emptySet()
            if (!permitted(ctx)) return@checkInternal emptySet()
            show(ctx, alerts, expectedOwnerId = ownerId, expectedOwnerGen = ownerGen)
        }

    private suspend fun checkInternal(
        c: Container,
        demo: Boolean,
        post: (suspend (List<EpisodeAlert>, Long, Long) -> Set<Long>)?,
    ): List<EpisodeAlert> = checkMutex.withLock {
        if (!c.a365.hasSession()) return@withLock emptyList()
        val ownerId = c.account.profile?.id ?: return@withLock emptyList()
        val ownerGen = c.account.generation
        fun stillOwner() = !c.account.unconfirmed && c.account.profile?.id == ownerId && c.account.generation == ownerGen

        val planned = c.prefs.alertsPlanned.first()
        val myStudio = c.prefs.alertsMyStudio.first()
        val preferred = runCatching { TranslationKind.valueOf(c.prefs.preferredKind.first()) }.getOrDefault(TranslationKind.VoiceRu)
        val studios = c.prefs.favouriteStudios.first().toMap()
        val favourites = studios.keys.toList()
        val entries = buildList {
            addAll(c.a365.allLists(ListStatus.Watching))
            if (planned) addAll(c.a365.allLists(ListStatus.Planned))
        }.distinctBy { it.seriesId }
        if (entries.isEmpty() || !stillOwner()) return@withLock emptyList()
        // One request for the cards tells which titles still air (or recently finished before our last seen mark).
        val cards = c.a365.cards(entries.map { it.seriesId }).associateBy { it.id }
        if (!stillOwner()) return@withLock emptyList()
        val initial = c.prefs.alertCursors()
        val baseline = ConcurrentHashMap(initial)
        val proposed = ConcurrentHashMap<Long, AlertCursor>()
        val gate = Semaphore(3)
        val alerts = coroutineScope {
            entries.filter { entry ->
                val cursor = initial[entry.seriesId]
                demo || cursor?.missing?.isNotEmpty() == true || shouldCheckSeries(entry, cards[entry.seriesId], cursor?.high)
            }.map { e ->
                async {
                    gate.withPermit {
                        runCatchingCancellable {
                            if (!stillOwner()) return@runCatchingCancellable null
                            val s = c.a365.series(e.seriesId, force = true)
                            val eps = s.playable.filter { it.number > 0 }
                            val newest = eps.maxByOrNull { it.number } ?: return@runCatchingCancellable null
                            val cursor = if (demo) AlertCursor(newest.number - 1) else initial[e.seriesId]
                            if (cursor == null) { baseline[e.seriesId] = AlertCursor(newest.number); return@runCatchingCancellable null }
                            baseline[e.seriesId] = cursor.advance(emptyList(), e.watched)
                            val freshEps = eps.filter { cursor.needs(it.number, e.watched) }.sortedBy { it.number }
                            if (freshEps.isEmpty()) {
                                baseline[e.seriesId] = baseline.getValue(e.seriesId).copy(high = maxOf(cursor.high, newest.number))
                                return@runCatchingCancellable null
                            }

                            val pick = c.prefs.pick(e.seriesId.toString())
                            val allTrs = c.a365.translations(freshEps.map { it.id }).filter { it.shown }.groupBy { it.episodeId }
                            if (!myStudio) {
                                val latestReady = freshEps.asReversed().firstNotNullOfOrNull { ep ->
                                    val trs = allTrs[ep.id].orEmpty()
                                    if (trs.isEmpty()) null else ep to trs
                                } ?: return@runCatchingCancellable null
                                val (_, trs) = latestReady
                                val mine = pick?.let { k -> Picker.best(trs.filter { it.pickKey == k }, 1080) }
                                val shown = mine ?: Picker.choose(trs, pick, preferred, favourites, 1080)
                                val waiting = if (pick != null && mine == null) studios[pick] ?: pick.substringAfter('|').replaceFirstChar { it.uppercase() } else null
                                val nums = freshEps.filter { it.id in allTrs }.map { it.number }.distinct()
                                proposed[e.seriesId] = cursor.advance(nums, e.watched)
                                EpisodeAlert(s, nums, shown, waiting)
                            } else {
                                val readyPairs = freshEps.mapNotNull { ep ->
                                    val epTrs = allTrs[ep.id].orEmpty()
                                    val chosen = if (pick != null) {
                                        Picker.best(epTrs.filter { it.pickKey == pick }, 1080)
                                    } else {
                                        Picker.best(epTrs.filter { it.kind == preferred }, 1080)
                                    }
                                    chosen?.let { ep to it }
                                }
                                // Not out the way the viewer watches yet: ask again next time, without moving the mark.
                                if (readyPairs.isEmpty()) return@runCatchingCancellable null
                                val nums = readyPairs.map { it.first.number }.distinct().sorted()
                                proposed[e.seriesId] = cursor.advance(nums, e.watched)
                                val shown = readyPairs.maxBy { it.first.number }.second
                                EpisodeAlert(s, nums, shown, null)
                            }
                        }.getOrNull()
                    }
                }
            }.awaitAll().filterNotNull()
        }
        if (!stillOwner()) return@withLock emptyList()
        val postedIds: Set<Long> = if (post != null && alerts.isNotEmpty()) {
            post(alerts, ownerId, ownerGen)
        } else {
            emptySet()
        }
        // Titles that left the followed lists stop being remembered; alert marks advance only for series actually posted (A1/A3).
        if (!demo && stillOwner()) {
            val followed = entries.mapTo(HashSet()) { it.seriesId }
            val merged = mergeSeenMarks(baseline, proposed, postedIds, followed)
            c.prefs.saveAlertCursors(merged, ownerId, ::stillOwner)
        }
        app.neifur.core.DebugLog.i("Alerts", "Checked ${entries.size} titles -> ${alerts.size} alerts (demo=$demo, posted=${postedIds.size})")
        alerts
    }

    /** "Вышла 7 серия", "Вышли 6 и 7 серии", "Вышли серии 5–8". */
    fun headline(numbers: List<Int>): String = when {
        numbers.size == 1 -> "Вышла ${numbers[0]} серия"
        numbers.size == 2 -> "Вышли ${numbers[0]} и ${numbers[1]} серии"
        numbers.zipWithNext().all { (a, b) -> b - a == 1 } -> "Вышли серии ${numbers.first()}–${numbers.last()}"
        else -> "Вышли серии ${numbers.joinToString(", ")}"
    }

    fun detail(a: EpisodeAlert): String {
        val t = a.translation
        val where = t?.let { if (it.author.isBlank()) it.kind.short else "${it.author}, ${it.kind.inline}" }
        return when {
            a.waitingFor != null && where != null -> "У ${a.waitingFor} пока нет, есть: $where"
            where != null -> where
            else -> "Уже на Anime 365"
        }
    }

    suspend fun show(
        ctx: Context,
        alerts: List<EpisodeAlert>,
        expectedOwnerId: Long? = null,
        expectedOwnerGen: Long? = null,
    ): Set<Long> {
        if (alerts.isEmpty() || !permitted(ctx)) return emptySet()
        val c = ctx.container
        fun ownerOk() = expectedOwnerId == null || (c.account.profile?.id == expectedOwnerId && c.account.generation == expectedOwnerGen)
        if (!ownerOk()) return emptySet()
        ensureChannel(ctx)
        val nm = NotificationManagerCompat.from(ctx)
        val postedIds = LinkedHashSet<Long>()
        alerts.forEach { a ->
            if (!ownerOk()) return postedIds
            val id = a.series.id
            val text = detail(a)
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_new_episode)
                .setColor(0xFF5CF2B0.toInt())
                .setContentTitle(a.series.title)
                .setContentText("${headline(a.numbers)} — $text")
                .setStyle(NotificationCompat.BigTextStyle().bigText("${headline(a.numbers)}\n$text"))
                .setLargeIcon(poster(ctx, a.series.posterUrl ?: a.series.posterUrlSmall))
                .setContentIntent(openTitle(ctx, id))
                .setAutoCancel(true)
                .setGroup(GROUP)
                .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                .build()
            if (ownerOk() && post(ctx, nm, notifId(id), n)) postedIds.add(id)
        }
        // Several titles at once fold into one group under a summary.
        if (postedIds.isNotEmpty() && ownerOk()) {
            val active = (ctx.getSystemService(NotificationManager::class.java).activeNotifications
                .count { it.notification.group == GROUP && it.id != SUMMARY_ID })
            if (active >= 2) {
                val postedAlerts = alerts.filter { it.series.id in postedIds }
                val summary = NotificationCompat.Builder(ctx, CHANNEL)
                    .setSmallIcon(R.drawable.ic_stat_new_episode)
                    .setColor(0xFF5CF2B0.toInt())
                    .setContentTitle("Новые серии")
                    .setStyle(NotificationCompat.InboxStyle().also { s -> postedAlerts.forEach { s.addLine("${it.series.title} — ${headline(it.numbers).lowercase()}") } })
                    .setGroup(GROUP).setGroupSummary(true).setAutoCancel(true)
                    .build()
                post(ctx, nm, SUMMARY_ID, summary)
            }
        }
        return postedIds
    }

    /** Posts only while Android allows it (the viewer can revoke the permission at any time). */
    @android.annotation.SuppressLint("MissingPermission") // checked right here, through permitted()
    private fun post(ctx: Context, nm: NotificationManagerCompat, id: Int, n: android.app.Notification): Boolean {
        if (!permitted(ctx)) return false
        return runCatching { nm.notify(id, n) }.isSuccess
    }

    private fun openTitle(ctx: Context, seriesId: Long): PendingIntent {
        val i = Intent(ctx, AppActivity::class.java)
            .putExtra(EXTRA_SERIES, seriesId.toString())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(ctx, notifId(seriesId), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** The poster, cropped to its middle square (the shade shows large icons square or round). */
    private suspend fun poster(ctx: Context, url: String?): Bitmap? {
        url ?: return null
        val req = ImageRequest.Builder(ctx).data(url).allowHardware(false).build()
        val bmp = (SingletonImageLoader.get(ctx).execute(req) as? SuccessResult)?.image?.toBitmap() ?: return null
        val side = minOf(bmp.width, bmp.height)
        val top = ((bmp.height - side) * 0.3f).toInt()
        return runCatching {
            Bitmap.createScaledBitmap(Bitmap.createBitmap(bmp, (bmp.width - side) / 2, top, side, side), 256, 256, true)
        }.getOrNull()
    }
}

class NewEpisodesWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val c = applicationContext.container
        val demo = inputData.getBoolean("demo", false)
        val ready = withTimeoutOrNull(20_000L) {
            if (!demo && !c.prefs.alerts.first()) return@withTimeoutOrNull false
            if (c.account.unconfirmed && runAttemptCount > 0) c.account.refresh().join()
            combine(c.account.state, c.account.awaitingConfirmation) { state, waiting -> confirmedAccount(state, waiting) }
                .first { it != null }
        } ?: return Result.retry()
        if (!ready) return Result.success()
        return runCatchingCancellable { EpisodeAlerts.checkAndShow(applicationContext, c, demo) }
            .fold({ Result.success() }, { if (runAttemptCount < 2) Result.retry() else Result.success() })
    }
}

internal fun confirmedAccount(state: AccountState, unconfirmed: Boolean): Boolean? = when {
    unconfirmed || state == AccountState.Unknown -> null
    else -> state is AccountState.SignedIn
}
