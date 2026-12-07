package app.neifur.seasonal

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import app.neifur.R
import app.neifur.ui.screens.formatWatchTime
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

private suspend fun loadPosterBitmap(ctx: Context, url: String?): Bitmap? {
    if (url.isNullOrBlank()) return null
    return runCatching {
        val req = ImageRequest.Builder(ctx)
            .data(url)
            .allowHardware(false)
            .size(420, 600)
            .build()
        val res = SingletonImageLoader.get(ctx).execute(req)
        res.image?.toBitmap()
    }.getOrNull()
}

private fun drawCenterCropBitmap(canvas: Canvas, bmp: Bitmap, dst: RectF, radius: Float) {
    val save = canvas.save()
    val clip = Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) }
    canvas.clipPath(clip)
    val scale = maxOf(dst.width() / bmp.width, dst.height() / bmp.height)
    val bw = bmp.width * scale
    val bh = bmp.height * scale
    val left = dst.centerX() - bw * 0.5f
    val top = dst.centerY() - bh * 0.5f
    val srcRect = RectF(left, top, left + bw, top + bh)
    canvas.drawBitmap(bmp, null, srcRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    canvas.restoreToCount(save)
}

private fun withAlpha(argb: Int, alpha: Int): Int =
    (argb and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)

/**
 * Renders a crisp 1080×1350 (4:5) dark aurora Wrapped card PNG into the app's cache folder for Telegram sharing.
 */
suspend fun exportWrappedCardPng(
    ctx: Context,
    report: WrappedReport,
    accentColor: Int,
    accentEndColor: Int,
): File = withContext(Dispatchers.IO) {
    val avatarBmp = loadPosterBitmap(ctx, report.avatarUrl)
    val posterBmps = report.topTitles.take(3).map { loadPosterBitmap(ctx, it.posterUrl) }

    val width = 1080
    val height = 1350
    val outBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(outBmp)

    val unbounded = runCatching { ResourcesCompat.getFont(ctx, R.font.unbounded) }.getOrNull()
        ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    val manrope = runCatching { ResourcesCompat.getFont(ctx, R.font.manrope) }.getOrNull()
        ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

    val bgInk = 0xFF08080D.toInt()
    val surface = 0xFF12121B.toInt()
    val lineCol = 0xFF282838.toInt()
    val textCol = 0xFFF3F1FA.toInt()
    val textDimCol = 0xFFA9A6BC.toInt()
    val textMuteCol = 0xFF74718A.toInt()

    // Base background + dual aurora glow
    canvas.drawColor(bgInk)
    val glow1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            width * 0.22f, height * 0.14f, width * 0.85f,
            intArrayOf(withAlpha(accentColor, 76), withAlpha(accentColor, 14), 0x00000000),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), glow1)

    val glow2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = RadialGradient(
            width * 0.86f, height * 0.78f, width * 0.72f,
            intArrayOf(withAlpha(accentEndColor, 58), withAlpha(accentEndColor, 10), 0x00000000),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), glow2)

    val padX = 68f
    val contentW = width - padX * 2f

    // Top row: wordmark "neifur 365" + scope pill
    val wordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(unbounded, Typeface.BOLD)
        color = textCol
        textSize = 42f
    }
    canvas.drawText("neifur", padX, 108f, wordPaint)
    val neifurW = wordPaint.measureText("neifur")
    val badgeRect = RectF(padX + neifurW + 14f, 70f, padX + neifurW + 114f, 114f)
    val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        shader = LinearGradient(badgeRect.left, badgeRect.top, badgeRect.right, badgeRect.bottom, accentColor, accentEndColor, Shader.TileMode.CLAMP)
    }
    canvas.drawRoundRect(badgeRect, 14f, 14f, badgePaint)
    val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(unbounded, Typeface.BOLD)
        color = bgInk
        textSize = 25f
        textAlign = Paint.Align.CENTER
    }
    canvas.drawText("365", badgeRect.centerX(), badgeRect.centerY() + 9f, badgeTextPaint)

    val scopeText = if (report.scope == WrappedScope.Year2026) "ИТОГИ ${report.targetYear}" else "АНИМЕ-ИТОГИ"
    val pillW = 240f
    val pillRect = RectF(width - padX - pillW, 68f, width - padX, 116f)
    canvas.drawRoundRect(pillRect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accentColor, 36) })
    canvas.drawRoundRect(pillRect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = withAlpha(accentColor, 110)
    })
    canvas.drawText(
        scopeText,
        pillRect.centerX(),
        pillRect.centerY() + 8f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(manrope, Typeface.BOLD)
            color = accentColor
            textSize = 23f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
        },
    )

    // Profile row
    val avSize = 112f
    val avRect = RectF(padX, 174f, padX + avSize, 174f + avSize)
    canvas.drawCircle(
        avRect.centerX(), avRect.centerY(), avSize * 0.5f + 5f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(avRect.left, avRect.top, avRect.right, avRect.bottom, accentColor, accentEndColor, Shader.TileMode.CLAMP)
        },
    )
    if (avatarBmp != null) {
        drawCenterCropBitmap(canvas, avatarBmp, avRect, avSize * 0.5f)
    } else {
        canvas.drawCircle(avRect.centerX(), avRect.centerY(), avSize * 0.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surface })
        val initial = report.profileName.firstOrNull()?.uppercaseChar()?.toString() ?: "N"
        canvas.drawText(
            initial,
            avRect.centerX(),
            avRect.centerY() + 14f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(unbounded, Typeface.BOLD)
                color = textCol
                textSize = 42f
                textAlign = Paint.Align.CENTER
            },
        )
    }

    val nameX = avRect.right + 28f
    val nameTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(unbounded, Typeface.BOLD)
        color = textCol
        textSize = 40f
    }
    val clippedName = TextUtils.ellipsize(report.profileName, nameTp, width - padX - nameX, TextUtils.TruncateAt.END).toString()
    canvas.drawText(clippedName, nameX, 224f, nameTp)
    canvas.drawText(
        report.archetype.title.uppercase(Locale.forLanguageTag("ru")),
        nameX,
        268f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(manrope, Typeface.BOLD)
            color = accentColor
            textSize = 24f
            letterSpacing = 0.06f
        },
    )

    // 2x2 Bento KPI grid
    val (watchValue, watchSub) = formatWatchTime(report.estimatedMinutes)
    val scoreValue = report.meanScore?.let {
        String.format(Locale.forLanguageTag("ru"), "%.2f", it).trimEnd('0').trimEnd(',', '.')
    } ?: "—"
    val kpis = listOf(
        Triple("СЕРИЙ", report.episodesCount.toString(), "${report.titlesCount} тайтлов"),
        Triple("ВРЕМЯ", watchValue, watchSub),
        Triple("СРЕДНЯЯ", scoreValue, if (report.ratedCount > 0) "оценка зрителя" else "без оценок"),
        Triple("ЗАВЕРШЕНО", report.completedCount.toString(), if (report.rewatchesCount > 0) "+ ${report.rewatchesCount} повтор." else "тайтлов до конца"),
    )

    val gridTop = 340f
    val gap = 22f
    val tileW = (contentW - gap) / 2f
    val tileH = 186f
    val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(surface, 235) }
    val tileBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = lineCol
    }

    kpis.forEachIndexed { idx, (label, value, sub) ->
        val col = idx % 2
        val row = idx / 2
        val left = padX + col * (tileW + gap)
        val top = gridTop + row * (tileH + gap)
        val r = RectF(left, top, left + tileW, top + tileH)
        canvas.drawRoundRect(r, 28f, 28f, tilePaint)
        canvas.drawRoundRect(r, 28f, 28f, tileBorder)
        canvas.drawText(
            label,
            left + 28f,
            top + 48f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(manrope, Typeface.BOLD)
                color = textMuteCol
                textSize = 20f
                letterSpacing = 0.1f
            },
        )
        canvas.drawText(
            value,
            left + 28f,
            top + 114f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(unbounded, Typeface.BOLD)
                color = textCol
                textSize = 52f
            },
        )
        canvas.drawText(
            sub,
            left + 28f,
            top + 154f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = manrope
                color = textDimCol
                textSize = 22f
            },
        )
    }

    // Top titles poster strip
    val topSectionY = gridTop + tileH * 2f + gap + 54f
    canvas.drawText(
        "ГЛАВНЫЕ ТАЙТЛЫ",
        padX,
        topSectionY,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(manrope, Typeface.BOLD)
            color = textMuteCol
            textSize = 22f
            letterSpacing = 0.1f
        },
    )

    val shownTitles = report.topTitles.take(3)
    if (shownTitles.isNotEmpty()) {
        val posterGap = 24f
        val posterW = (contentW - posterGap * 2f) / 3f
        val posterH = posterW / 0.70f
        val postersTop = topSectionY + 26f
        val titleTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(manrope, Typeface.BOLD)
            color = textCol
            textSize = 23f
        }
        shownTitles.forEachIndexed { idx, item ->
            val left = padX + idx * (posterW + posterGap)
            val rect = RectF(left, postersTop, left + posterW, postersTop + posterH)
            val bmp = posterBmps.getOrNull(idx)
            if (bmp != null) {
                drawCenterCropBitmap(canvas, bmp, rect, 24f)
            } else {
                canvas.drawRoundRect(rect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surface })
            }
            canvas.drawRoundRect(rect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = lineCol
            })
            val label = TextUtils.ellipsize("${idx + 1}. ${item.title}", titleTp, posterW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(label, left + 2f, rect.bottom + 34f, titleTp)
        }
    }

    // Footer pill with top genres + studio/rhythm
    val footerTop = 1212f
    val footerRect = RectF(padX, footerTop, width - padX, 1292f)
    canvas.drawRoundRect(footerRect, 24f, 24f, tilePaint)
    canvas.drawRoundRect(footerRect, 24f, 24f, tileBorder)
    val summaryParts = buildList {
        val genres = report.topGenres.take(2).joinToString(" · ") { it.name }
        if (genres.isNotEmpty()) add(genres)
        report.favoriteStudio?.let { add(it) }
    }.joinToString("  •  ").ifEmpty { report.preferredFormatLabel }
    val footerTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(manrope, Typeface.BOLD)
        color = textDimCol
        textSize = 24f
    }
    val clippedFooter = TextUtils.ellipsize(summaryParts, footerTp, footerRect.width() - 48f, TextUtils.TruncateAt.END).toString()
    canvas.drawText(clippedFooter, footerRect.left + 26f, footerRect.centerY() + 9f, footerTp)

    val dir = File(ctx.cacheDir, "wrapped").apply { mkdirs() }
    val outFile = File(dir, "neifur-wrapped-${report.targetYear}.png")
    FileOutputStream(outFile).use { fos ->
        outBmp.compress(Bitmap.CompressFormat.PNG, 96, fos)
    }
    outBmp.recycle()
    outFile
}

fun shareWrappedCard(ctx: Context, file: File) {
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_TEXT, "Мои аниме-итоги в Neifur 365")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(intent, "Поделиться итогами"))
}
