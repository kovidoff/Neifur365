package app.neifur.seasonal

import android.content.ContentValues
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
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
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
import kotlin.math.cos
import kotlin.math.sin

enum class WrappedCardTheme(
    val title: String,
    val bgTop: Int,
    val bgBottom: Int,
    val fixedAccent: Int?,
    val fixedAccentEnd: Int?,
    val pureBlack: Boolean = false,
) {
    Aurora(
        title = "Сияние",
        bgTop = 0xFF070C12.toInt(),
        bgBottom = 0xFF0A141D.toInt(),
        fixedAccent = 0xFF7CE8FF.toInt(),
        fixedAccentEnd = 0xFF5EEAD4.toInt(),
    ),
    Neon(
        title = "Неон",
        bgTop = 0xFF08080D.toInt(),
        bgBottom = 0xFF0F0E19.toInt(),
        fixedAccent = null,
        fixedAccentEnd = null,
    ),
    Rubin(
        title = "Рубин",
        bgTop = 0xFF0F080C.toInt(),
        bgBottom = 0xFF170B11.toInt(),
        fixedAccent = 0xFFFF6B81.toInt(),
        fixedAccentEnd = 0xFFFFD166.toInt(),
    ),
    Amoled(
        title = "AMOLED",
        bgTop = 0xFF000000.toInt(),
        bgBottom = 0xFF000000.toInt(),
        fixedAccent = 0xFFD8E4FF.toInt(),
        fixedAccentEnd = 0xFF8EC5FF.toInt(),
        pureBlack = true,
    ),
}

enum class WrappedCardFormat(val label: String, val width: Int, val height: Int) {
    Feed4x5("4:5 Пост", 1080, 1350),
    Story9x16("9:16 Сторис", 1080, 1920),
}

private suspend fun loadPosterBitmap(ctx: Context, url: String?): Bitmap? {
    if (url.isNullOrBlank()) return null
    return runCatching {
        val req = ImageRequest.Builder(ctx)
            .data(url)
            .allowHardware(false)
            .size(440, 620)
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

private fun drawSnowflakeGlyph(canvas: Canvas, cx: Float, cy: Float, r: Float, paint: Paint) {
    for (i in 0 until 3) {
        val angle = (i * Math.PI / 3.0).toFloat()
        val dx = cos(angle) * r
        val dy = sin(angle) * r
        canvas.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, paint)
    }
}

private fun makeTextPaint(
    baseFont: Typeface,
    weight: Int,
    colorArgb: Int,
    sizePx: Float,
    tracking: Float = 0f,
    align: Paint.Align = Paint.Align.LEFT,
): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
    typeface = if (weight >= 650) Typeface.create(baseFont, Typeface.BOLD) else baseFont
    // Apply explicit variable font axis weight so Manrope & Unbounded render crisp and thick instead of thin 400.
    fontVariationSettings = "'wght' $weight"
    color = colorArgb
    textSize = sizePx
    letterSpacing = tracking
    textAlign = align
}

private fun drawGlassCard(
    canvas: Canvas,
    rect: RectF,
    radius: Float,
    fillPaint: Paint,
    borderPaint: Paint,
) {
    canvas.drawRoundRect(rect, radius, radius, fillPaint)
    canvas.drawRoundRect(rect, radius, radius, borderPaint)
    // Subtle top specular highlight edge for layered OLED depth
    val save = canvas.save()
    val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
    canvas.clipPath(clip)
    val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 2f
        shader = LinearGradient(
            rect.left, rect.top, rect.right, rect.top,
            intArrayOf(0x00FFFFFF, 0x26FFFFFF, 0x00FFFFFF),
            floatArrayOf(0.05f, 0.5f, 0.95f),
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawLine(rect.left + radius * 0.4f, rect.top + 1.5f, rect.right - radius * 0.4f, rect.top + 1.5f, rimPaint)
    canvas.restoreToCount(save)
}

/**
 * Renders a crisp 1080×1350 (4:5) or 1080×1920 (9:16) dark aurora Wrapped card PNG into the app's cache folder.
 */
suspend fun exportWrappedCardPng(
    ctx: Context,
    report: WrappedReport,
    theme: WrappedCardTheme,
    format: WrappedCardFormat,
    activeAccent: Int,
    activeAccentEnd: Int,
): File = withContext(Dispatchers.IO) {
    val avatarBmp = loadPosterBitmap(ctx, report.avatarUrl)
    val posterBmps = report.topTitles.take(3).map { loadPosterBitmap(ctx, it.posterUrl) }

    val width = format.width
    val height = format.height
    val isStory = format == WrappedCardFormat.Story9x16
    val accentColor = theme.fixedAccent ?: activeAccent
    val accentEndColor = theme.fixedAccentEnd ?: activeAccentEnd

    val outBmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(outBmp)

    val unbounded = runCatching { ResourcesCompat.getFont(ctx, R.font.unbounded) }.getOrNull()
        ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    val manrope = runCatching { ResourcesCompat.getFont(ctx, R.font.manrope) }.getOrNull()
        ?: Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)

    val surface = if (theme.pureBlack) 0xFF0B0C11.toInt() else 0xFF131420.toInt()
    val lineCol = if (theme.pureBlack) 0xFF282B3A.toInt() else 0xFF32354C.toInt()
    val textCol = 0xFFF7F6FC.toInt()
    val textDimCol = 0xFFC5C2D8.toInt()
    val textMuteCol = 0xFF938FAD.toInt()

    // Background gradient + dual aurora glow
    canvas.drawRect(
        0f, 0f, width.toFloat(), height.toFloat(),
        Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, height.toFloat(), theme.bgTop, theme.bgBottom, Shader.TileMode.CLAMP)
        },
    )
    if (!theme.pureBlack) {
        canvas.drawRect(
            0f, 0f, width.toFloat(), height.toFloat(),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    width * 0.22f, height * 0.14f, width * 0.92f,
                    intArrayOf(withAlpha(accentColor, 82), withAlpha(accentColor, 16), 0x00000000),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP,
                )
            },
        )
        canvas.drawRect(
            0f, 0f, width.toFloat(), height.toFloat(),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    width * 0.85f, height * 0.78f, width * 0.82f,
                    intArrayOf(withAlpha(accentEndColor, 62), withAlpha(accentEndColor, 12), 0x00000000),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP,
                )
            },
        )
    }

    // Subtle decorative vector snowflakes
    val flakePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(0xFFEAF4FF.toInt(), 36)
        strokeWidth = 2.6f
        strokeCap = Paint.Cap.ROUND
    }
    drawSnowflakeGlyph(canvas, width * 0.89f, height * 0.085f, 14f, flakePaint)
    drawSnowflakeGlyph(canvas, width * 0.10f, height * 0.36f, 10f, flakePaint)
    drawSnowflakeGlyph(canvas, width * 0.92f, height * 0.62f, 12f, flakePaint)
    drawSnowflakeGlyph(canvas, width * 0.14f, height * 0.89f, 11f, flakePaint)

    val padX = 64f
    val contentW = width - padX * 2f
    val topMargin = if (isStory) 114f else 52f

    // Header: wordmark + Anime 365 scope pill
    val wordPaint = makeTextPaint(unbounded, 750, textCol, 43f)
    canvas.drawText("neifur", padX, topMargin + 38f, wordPaint)
    val neifurW = wordPaint.measureText("neifur")
    val badgeRect = RectF(padX + neifurW + 14f, topMargin, padX + neifurW + 114f, topMargin + 44f)
    canvas.drawRoundRect(
        badgeRect, 14f, 14f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(badgeRect.left, badgeRect.top, badgeRect.right, badgeRect.bottom, accentColor, accentEndColor, Shader.TileMode.CLAMP)
        },
    )
    canvas.drawText(
        "365",
        badgeRect.centerX(),
        badgeRect.centerY() + 9f,
        makeTextPaint(unbounded, 800, 0xFF08080D.toInt(), 25f, align = Paint.Align.CENTER),
    )

    val scopeText = if (report.scope == WrappedScope.Year2026) "ИТОГИ ${report.targetYear} · ANIME 365" else "ИТОГИ · ANIME 365"
    val pillPaint = makeTextPaint(manrope, 750, accentColor, 20f, tracking = 0.05f, align = Paint.Align.CENTER)
    val pillW = pillPaint.measureText(scopeText) + 42f
    val pillRect = RectF(width - padX - pillW, topMargin - 2f, width - padX, topMargin + 46f)
    canvas.drawRoundRect(pillRect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accentColor, 40) })
    canvas.drawRoundRect(pillRect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
        color = withAlpha(accentColor, 140)
    })
    canvas.drawText(scopeText, pillRect.centerX(), pillRect.centerY() + 7f, pillPaint)

    // Profile + Archetype block
    val profTop = if (isStory) topMargin + 106f else topMargin + 76f
    val avSize = if (isStory) 124f else 98f
    val avRect = RectF(padX, profTop, padX + avSize, profTop + avSize)
    canvas.drawCircle(
        avRect.centerX(), avRect.centerY(), avSize * 0.5f + 5.5f,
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
            makeTextPaint(unbounded, 750, textCol, 44f, align = Paint.Align.CENTER),
        )
    }

    val nameX = avRect.right + 28f
    val nameTp = makeTextPaint(unbounded, 750, textCol, if (isStory) 42f else 40f)
    val clippedName = TextUtils.ellipsize(report.profileName, nameTp, width - padX - nameX, TextUtils.TruncateAt.END).toString()
    canvas.drawText(clippedName, nameX, profTop + (if (isStory) 48f else 42f), nameTp)
    val archTp = makeTextPaint(manrope, 800, accentColor, if (isStory) 25f else 23f, tracking = 0.05f)
    val clippedArch = TextUtils.ellipsize(
        report.archetype.title.uppercase(Locale.forLanguageTag("ru")),
        archTp,
        width - padX - nameX,
        TextUtils.TruncateAt.END,
    ).toString()
    canvas.drawText(clippedArch, nameX, profTop + (if (isStory) 92f else 80f), archTp)

    var cursorY = avRect.bottom + (if (isStory) 44f else 28f)
    if (isStory) {
        val tagTp = makeTextPaint(manrope, 600, textDimCol, 27f)
        val tagLayout = StaticLayout.Builder.obtain(report.archetype.tagline, 0, report.archetype.tagline.length, tagTp, contentW.toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        canvas.save()
        canvas.translate(padX, cursorY)
        tagLayout.draw(canvas)
        canvas.restore()
        cursorY += tagLayout.height + 34f
    }

    // 2x2 Bento KPI grid with crisp variable font weights and specular highlight edge
    val (watchValue, rawWatchSub) = formatWatchTime(report.estimatedMinutes)
    val watchSub = if (report.estimatedMinutes in 60 until 24 * 60 && report.watchSubtitle != null) {
        report.watchSubtitle
    } else rawWatchSub
    val scoreValue = report.meanScore?.let {
        String.format(Locale.forLanguageTag("ru"), "%.2f", it).trimEnd('0').trimEnd(',', '.')
    } ?: "—"
    val titlesWord = pluralRu(report.titlesCount, "тайтл", "тайтла", "тайтлов")
    val rewatchWord = pluralRu(report.rewatchesCount, "пересмотр", "пересмотра", "пересмотров")
    val kpis = listOf(
        Triple("СЕРИЙ", report.episodesCount.toString(), "${report.titlesCount} $titlesWord"),
        Triple("ВРЕМЯ", watchValue, watchSub),
        Triple("СРЕДНЯЯ", scoreValue, report.worldComparison?.verdictTitle ?: if (report.ratedCount > 0) "оценка зрителя" else "без оценок"),
        Triple("ЗАВЕРШЕНО", report.completedCount.toString(), if (report.rewatchesCount > 0) "+ ${report.rewatchesCount} $rewatchWord" else "досмотрено до конца"),
    )

    val gap = if (isStory) 22f else 18f
    val tileW = (contentW - gap) / 2f
    val tileH = if (isStory) 206f else 164f
    val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(surface, 242) }
    val tileBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
        color = lineCol
    }

    kpis.forEachIndexed { idx, (label, value, sub) ->
        val col = idx % 2
        val row = idx / 2
        val left = padX + col * (tileW + gap)
        val top = cursorY + row * (tileH + gap)
        val r = RectF(left, top, left + tileW, top + tileH)
        drawGlassCard(canvas, r, 28f, tilePaint, tileBorder)

        // Subtle accent pill dot in top-left of card
        val tileAccent = if (idx % 2 == 0) accentColor else accentEndColor
        canvas.drawCircle(left + 32f, top + 40f, 4.5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = tileAccent })
        canvas.drawText(
            label,
            left + 48f,
            top + 47f,
            makeTextPaint(manrope, 800, textMuteCol, 21f, tracking = 0.08f),
        )
        canvas.drawText(
            value,
            left + 28f,
            top + if (isStory) 124f else 108f,
            makeTextPaint(unbounded, 800, textCol, if (value.length > 5) 46f else 56f),
        )
        val subTp = makeTextPaint(manrope, 650, textDimCol, 23f)
        val clippedSub = TextUtils.ellipsize(sub, subTp, tileW - 54f, TextUtils.TruncateAt.END).toString()
        canvas.drawText(clippedSub, left + 28f, top + if (isStory) 172f else 142f, subTp)
    }

    cursorY += tileH * 2f + gap + (if (isStory) 54f else 34f)

    // Top-3 titles poster strip
    canvas.drawText(
        "ГЛАВНЫЕ ТАЙТЛЫ",
        padX,
        cursorY,
        makeTextPaint(manrope, 800, textMuteCol, 22f, tracking = 0.08f),
    )

    val shownTitles = report.topTitles.take(3)
    var postersBottom = cursorY + 340f
    if (shownTitles.isNotEmpty()) {
        val posterGap = 24f
        val posterW = (contentW - posterGap * 2f) / 3f
        val posterH = if (isStory) posterW / 0.70f else posterW / 0.76f
        val postersTop = cursorY + (if (isStory) 24f else 18f)
        val titleTp = makeTextPaint(manrope, 750, textCol, 24f)
        shownTitles.forEachIndexed { idx, item ->
            val left = padX + idx * (posterW + posterGap)
            val rect = RectF(left, postersTop, left + posterW, postersTop + posterH)
            if (idx == 0) {
                // Soft glow behind #1 poster
                val glowRect = RectF(rect.left - 8f, rect.top - 8f, rect.right + 8f, rect.bottom + 8f)
                canvas.drawRoundRect(
                    glowRect, 28f, 28f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accentColor, 42) },
                )
            }
            val bmp = posterBmps.getOrNull(idx)
            if (bmp != null) {
                drawCenterCropBitmap(canvas, bmp, rect, 24f)
            } else {
                canvas.drawRoundRect(rect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = surface })
            }
            canvas.drawRoundRect(rect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = if (idx == 0) 3.5f else 2f
                color = if (idx == 0) withAlpha(accentColor, 220) else lineCol
            })
            // Rank pill in top-left corner of poster
            val rankRect = RectF(left + 14f, postersTop + 14f, left + 80f, postersTop + 56f)
            canvas.drawRoundRect(rankRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 0) accentColor else 0xD9090910.toInt()
            })
            canvas.drawText(
                "#${idx + 1}",
                rankRect.centerX(),
                rankRect.centerY() + 8f,
                makeTextPaint(unbounded, 800, if (idx == 0) 0xFF08080D.toInt() else textCol, 22f, align = Paint.Align.CENTER),
            )
            val label = TextUtils.ellipsize(item.title, titleTp, posterW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(label, left + 2f, rect.bottom + 34f, titleTp)
        }
        postersBottom = postersTop + posterH + 54f
    }

    // Extra highlight strip for 9:16 Stories format
    if (isStory) {
        val insightTop = postersBottom + 24f
        val insightRect = RectF(padX, insightTop, width - padX, insightTop + 178f)
        drawGlassCard(canvas, insightRect, 26f, tilePaint, tileBorder)
        val gem = report.worldComparison?.hiddenGem
        val drop = report.worldComparison?.unpopularDrop
        val animStudio = report.topAnimationStudio
        val highlightHeader = when {
            gem != null -> "СКРЫТЫЙ АЛМАЗ"
            animStudio != null -> "ЛЮБИМАЯ АНИМЕ-СТУДИЯ"
            drop != null -> "ПРОТИВ МНЕНИЯ БОЛЬШИНСТВА"
            report.eraStats != null -> "АНИМЕ-ЭПОХА · ${report.eraStats.meanYear}"
            else -> if (report.scope == WrappedScope.Year2026) "ИНСАЙТ ГОДА" else "ИНСАЙТ КОЛЛЕКЦИИ"
        }
        val highlightBody = when {
            gem != null ->
                "${gem.title} — твоя ${gem.userScore} против мировых ${String.format(Locale.forLanguageTag("ru"), "%.1f", gem.worldScore)}"
            animStudio != null ->
                "${animStudio.name} · ${animStudio.caption}"
            drop != null ->
                "${drop.title} — у тебя ${drop.userScore} против мировых ${String.format(Locale.forLanguageTag("ru"), "%.1f", drop.worldScore)}"
            report.eraStats != null -> report.eraStats.eraCaption
            else -> report.scaleComparison
        }
        canvas.drawText(
            highlightHeader,
            insightRect.left + 28f,
            insightRect.top + 48f,
            makeTextPaint(manrope, 800, accentColor, 21f, tracking = 0.08f),
        )
        val bodyTp = makeTextPaint(manrope, 650, textCol, 27f)
        val bodyLayout = StaticLayout.Builder.obtain(highlightBody, 0, highlightBody.length, bodyTp, (insightRect.width() - 56f).toInt())
            .setMaxLines(2)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        canvas.save()
        canvas.translate(insightRect.left + 28f, insightRect.top + 72f)
        bodyLayout.draw(canvas)
        canvas.restore()
    }

    // Bottom footer summary pill
    val footerTop = height - (if (isStory) 168f else 110f)
    val footerH = if (isStory) 84f else 74f
    val footerRect = RectF(padX, footerTop, width - padX, footerTop + footerH)
    drawGlassCard(canvas, footerRect, 24f, tilePaint, tileBorder)
    val studioFooter = when {
        report.topAnimationStudio != null -> report.topAnimationStudio.name
        report.favoriteStudio != null && report.favoriteStudioKind == WrappedStudioKind.Subtitles ->
            "${report.favoriteStudio} (субтитры)"
        report.favoriteStudio != null && report.favoriteStudioKind == WrappedStudioKind.Raw ->
            "${report.favoriteStudio} (RAW)"
        report.favoriteStudio != null -> report.favoriteStudio
        else -> report.preferredFormatLabel
    }
    val summaryParts = buildList {
        val genres = report.topGenres.take(2).joinToString(" · ") { it.name }
        if (genres.isNotEmpty()) add(genres)
        add(studioFooter)
        report.peakDayOfWeek?.let { add(it.dayLabel) }
    }.joinToString("  •  ")
    val footerTp = makeTextPaint(manrope, 700, textDimCol, 24f)
    val clippedFooter = TextUtils.ellipsize(summaryParts, footerTp, footerRect.width() - 52f, TextUtils.TruncateAt.END).toString()
    canvas.drawText(clippedFooter, footerRect.left + 26f, footerRect.centerY() + 8f, footerTp)

    val dir = File(ctx.cacheDir, "wrapped").apply { mkdirs() }
    val outFile = File(dir, "neifur-wrapped-${report.targetYear}-${theme.name.lowercase()}-${format.width}x${format.height}.png")
    try {
        FileOutputStream(outFile).use { fos ->
            check(outBmp.compress(Bitmap.CompressFormat.PNG, 96, fos)) { "PNG compress failed" }
        }
    } finally {
        outBmp.recycle()
    }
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

/**
 * Saves the generated Wrapped PNG card into the device's Pictures/Neifur 365 folder without extra permissions (API 29+).
 */
suspend fun saveWrappedCardToGallery(ctx: Context, file: File): Boolean = withContext(Dispatchers.IO) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext false
    runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Neifur 365")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = ctx.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
        var published = false
        try {
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: return@runCatching false
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            published = resolver.update(uri, values, null, null) > 0
            published
        } catch (_: Throwable) {
            false
        } finally {
            if (!published) {
                runCatching { resolver.delete(uri, null, null) }
            }
        }
    }.getOrDefault(false)
}
