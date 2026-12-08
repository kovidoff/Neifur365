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

    val surface = if (theme.pureBlack) 0xFF0C0D12.toInt() else 0xFF12131C.toInt()
    val lineCol = if (theme.pureBlack) 0xFF232530.toInt() else 0xFF292B3D.toInt()
    val textCol = 0xFFF3F1FA.toInt()
    val textDimCol = 0xFFA9A6BC.toInt()
    val textMuteCol = 0xFF74718A.toInt()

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
                    width * 0.22f, height * 0.14f, width * 0.9f,
                    intArrayOf(withAlpha(accentColor, 76), withAlpha(accentColor, 14), 0x00000000),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            },
        )
        canvas.drawRect(
            0f, 0f, width.toFloat(), height.toFloat(),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    width * 0.85f, height * 0.78f, width * 0.78f,
                    intArrayOf(withAlpha(accentEndColor, 58), withAlpha(accentEndColor, 10), 0x00000000),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
            },
        )
    }

    // Subtle decorative vector snowflakes
    val flakePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(0xFFEAF4FF.toInt(), 30)
        strokeWidth = 2.4f
        strokeCap = Paint.Cap.ROUND
    }
    drawSnowflakeGlyph(canvas, width * 0.88f, height * 0.09f, 14f, flakePaint)
    drawSnowflakeGlyph(canvas, width * 0.12f, height * 0.36f, 10f, flakePaint)
    drawSnowflakeGlyph(canvas, width * 0.91f, height * 0.62f, 12f, flakePaint)
    drawSnowflakeGlyph(canvas, width * 0.16f, height * 0.89f, 11f, flakePaint)

    val padX = 68f
    val contentW = width - padX * 2f
    val topMargin = if (isStory) 118f else 54f

    // Header: wordmark + Anime 365 scope pill
    val wordPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(unbounded, Typeface.BOLD)
        color = textCol
        textSize = 42f
    }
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
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(unbounded, Typeface.BOLD)
            color = 0xFF08080D.toInt()
            textSize = 25f
            textAlign = Paint.Align.CENTER
        },
    )

    val scopeText = if (report.scope == WrappedScope.Year2026) "ИТОГИ ${report.targetYear} · ANIME 365" else "ИТОГИ · ANIME 365"
    val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(manrope, Typeface.BOLD)
        color = accentColor
        textSize = 20f
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.06f
    }
    val pillW = pillPaint.measureText(scopeText) + 42f
    val pillRect = RectF(width - padX - pillW, topMargin - 2f, width - padX, topMargin + 46f)
    canvas.drawRoundRect(pillRect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accentColor, 34) })
    canvas.drawRoundRect(pillRect, 24f, 24f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = withAlpha(accentColor, 115)
    })
    canvas.drawText(scopeText, pillRect.centerX(), pillRect.centerY() + 7f, pillPaint)

    // Profile + Archetype block
    val profTop = if (isStory) topMargin + 110f else topMargin + 78f
    val avSize = if (isStory) 124f else 96f
    val avRect = RectF(padX, profTop, padX + avSize, profTop + avSize)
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
                textSize = 44f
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
    canvas.drawText(clippedName, nameX, profTop + (if (isStory) 48f else 42f), nameTp)
    val archTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(manrope, Typeface.BOLD)
        color = accentColor
        textSize = if (isStory) 24f else 22f
        letterSpacing = 0.06f
    }
    val clippedArch = TextUtils.ellipsize(
        report.archetype.title.uppercase(Locale.forLanguageTag("ru")),
        archTp,
        width - padX - nameX,
        TextUtils.TruncateAt.END,
    ).toString()
    canvas.drawText(clippedArch, nameX, profTop + (if (isStory) 92f else 78f), archTp)

    var cursorY = avRect.bottom + (if (isStory) 46f else 28f)
    if (isStory) {
        val tagTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = manrope
            color = textDimCol
            textSize = 26f
        }
        val tagLayout = StaticLayout.Builder.obtain(report.archetype.tagline, 0, report.archetype.tagline.length, tagTp, contentW.toInt())
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(padX, cursorY)
        tagLayout.draw(canvas)
        canvas.restore()
        cursorY += tagLayout.height + 36f
    }

    // 2x2 Bento KPI grid
    val (watchValue, watchSub) = formatWatchTime(report.estimatedMinutes)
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
    val tileH = if (isStory) 204f else 160f
    val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(surface, 238) }
    val tileBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = lineCol
    }

    kpis.forEachIndexed { idx, (label, value, sub) ->
        val col = idx % 2
        val row = idx / 2
        val left = padX + col * (tileW + gap)
        val top = cursorY + row * (tileH + gap)
        val r = RectF(left, top, left + tileW, top + tileH)
        canvas.drawRoundRect(r, 28f, 28f, tilePaint)
        canvas.drawRoundRect(r, 28f, 28f, tileBorder)
        canvas.drawText(
            label, left + 28f, top + 48f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(manrope, Typeface.BOLD)
                color = textMuteCol
                textSize = 20f
                letterSpacing = 0.1f
            },
        )
        canvas.drawText(
            value, left + 28f, top + if (isStory) 122f else 104f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(unbounded, Typeface.BOLD)
                color = textCol
                textSize = if (value.length > 5) 44f else 52f
            },
        )
        val subTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = manrope
            color = textDimCol
            textSize = 21f
        }
        val clippedSub = TextUtils.ellipsize(sub, subTp, tileW - 52f, TextUtils.TruncateAt.END).toString()
        canvas.drawText(clippedSub, left + 28f, top + if (isStory) 168f else 138f, subTp)
    }

    cursorY += tileH * 2f + gap + (if (isStory) 56f else 36f)

    // Top-3 titles poster strip
    canvas.drawText(
        "ГЛАВНЫЕ ТАЙТЛЫ",
        padX,
        cursorY,
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create(manrope, Typeface.BOLD)
            color = textMuteCol
            textSize = 22f
            letterSpacing = 0.1f
        },
    )

    val shownTitles = report.topTitles.take(3)
    var postersBottom = cursorY + 340f
    if (shownTitles.isNotEmpty()) {
        val posterGap = 24f
        val posterW = (contentW - posterGap * 2f) / 3f
        val posterH = if (isStory) posterW / 0.70f else posterW / 0.75f
        val postersTop = cursorY + (if (isStory) 24f else 20f)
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
                color = if (idx == 0) withAlpha(accentColor, 180) else lineCol
            })
            // Rank pill in top-left corner of poster
            val rankRect = RectF(left + 14f, postersTop + 14f, left + 76f, postersTop + 54f)
            canvas.drawRoundRect(rankRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 0) accentColor else 0xCC090910.toInt()
            })
            canvas.drawText(
                "#${idx + 1}",
                rankRect.centerX(),
                rankRect.centerY() + 8f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = Typeface.create(unbounded, Typeface.BOLD)
                    color = if (idx == 0) 0xFF08080D.toInt() else textCol
                    textSize = 21f
                    textAlign = Paint.Align.CENTER
                },
            )
            val label = TextUtils.ellipsize(item.title, titleTp, posterW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(label, left + 2f, rect.bottom + 34f, titleTp)
        }
        postersBottom = postersTop + posterH + 54f
    }

    // Extra highlight strip for 9:16 Stories format
    if (isStory) {
        val insightTop = postersBottom + 24f
        val insightRect = RectF(padX, insightTop, width - padX, insightTop + 172f)
        canvas.drawRoundRect(insightRect, 26f, 26f, tilePaint)
        canvas.drawRoundRect(insightRect, 26f, 26f, tileBorder)
        val gem = report.worldComparison?.hiddenGem
        val drop = report.worldComparison?.unpopularDrop
        val highlightHeader = when {
            gem != null -> "СКРЫТЫЙ АЛМАЗ"
            drop != null -> "ПРОТИВ МНЕНИЯ БОЛЬШИНСТВА"
            report.eraStats != null -> "АНИМЕ-ЭПОХА · ${report.eraStats.meanYear}"
            else -> "ИНСАЙТ ГОДА"
        }
        val highlightBody = when {
            gem != null ->
                "${gem.title} — твоя ${gem.userScore} против мировых ${String.format(Locale.forLanguageTag("ru"), "%.1f", gem.worldScore)}"
            drop != null ->
                "${drop.title} — у тебя ${drop.userScore} против мировых ${String.format(Locale.forLanguageTag("ru"), "%.1f", drop.worldScore)}"
            report.eraStats != null -> report.eraStats.eraCaption
            else -> report.scaleComparison
        }
        canvas.drawText(
            highlightHeader,
            insightRect.left + 28f,
            insightRect.top + 46f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = Typeface.create(manrope, Typeface.BOLD)
                color = accentColor
                textSize = 20f
                letterSpacing = 0.08f
            },
        )
        val bodyTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = manrope
            color = textCol
            textSize = 26f
        }
        val bodyLayout = StaticLayout.Builder.obtain(highlightBody, 0, highlightBody.length, bodyTp, (insightRect.width() - 56f).toInt())
            .setMaxLines(2)
            .build()
        canvas.save()
        canvas.translate(insightRect.left + 28f, insightRect.top + 68f)
        bodyLayout.draw(canvas)
        canvas.restore()
    }

    // Bottom footer summary pill
    val footerTop = height - (if (isStory) 168f else 114f)
    val footerH = if (isStory) 82f else 74f
    val footerRect = RectF(padX, footerTop, width - padX, footerTop + footerH)
    canvas.drawRoundRect(footerRect, 24f, 24f, tilePaint)
    canvas.drawRoundRect(footerRect, 24f, 24f, tileBorder)
    val studioFooter = when {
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
    val footerTp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(manrope, Typeface.BOLD)
        color = textDimCol
        textSize = 23f
    }
    val clippedFooter = TextUtils.ellipsize(summaryParts, footerTp, footerRect.width() - 48f, TextUtils.TruncateAt.END).toString()
    canvas.drawText(clippedFooter, footerRect.left + 26f, footerRect.centerY() + 8f, footerTp)

    val dir = File(ctx.cacheDir, "wrapped").apply { mkdirs() }
    val outFile = File(dir, "neifur-wrapped-${report.targetYear}-${theme.name.lowercase()}-${format.width}x${format.height}.png")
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
        try {
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: return@runCatching false
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } catch (t: Throwable) {
            resolver.delete(uri, null, null)
            false
        }
    }.getOrDefault(false)
}
