package com.example.githubwidget.ui.stats

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.graphics.ColorUtils
import com.example.githubwidget.data.Stats
import com.example.githubwidget.data.UserData
import com.example.githubwidget.design.Background
import com.example.githubwidget.design.NumberFont
import com.example.githubwidget.design.Palettes
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.widget.GraphPainter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.Year
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

enum class ShareTemplate(val label: String) {
    EDITORIAL_DARK("Editorial"),
    NOTHING_OS("Nothing OS"),
    LINEAR_AMOLED("Linear AMOLED"),
    LIQUID_GLASS("Liquid Glass"),
    MD3E_BENTO("MD3E Bento"),
    CLEAN_LIGHT("Clean Light"),
}

enum class ShareFormat(val label: String, val width: Int, val height: Int) {
    SQUARE("1:1", 1080, 1080),
    POST("4:5", 1080, 1350),
    STORY("9:16", 1080, 1920),
    WIDE("16:9", 1600, 900),
}

enum class ShareHeadline(val label: String) {
    TOTAL("Total"),
    STREAK("Streak"),
    ACTIVE_DAYS("Active days"),
}

enum class ExportType(val label: String, val mimeType: String, val ext: String) {
    PNG("PNG", "image/png", "png"),
    GIF("GIF", "image/gif", "gif"),
    MP4("MP4", "video/mp4", "mp4"),
}

data class ShareConfig(
    val template: ShareTemplate = ShareTemplate.EDITORIAL_DARK,
    val format: ShareFormat = ShareFormat.POST,
    val headline: ShareHeadline = ShareHeadline.TOTAL,
    val exportType: ExportType = ExportType.PNG,
    val showProfile: Boolean = true,
    val showArchetype: Boolean = true,
    val showPeakCallout: Boolean = true,
    val showStatsStrip: Boolean = true,
    val showBranding: Boolean = true,
)

/** Builds the "Share your year" poster and hands it to the Android share sheet. */
internal object ShareImage {

    private data class PosterTheme(
        val bgTop: Int,
        val bgBottom: Int,
        val tileBg: Int,
        val tileBorder: Int,
        val textPrimary: Int,
        val textSecondary: Int,
        val accent: Int,
        val levels: IntArray,
        val isDark: Boolean,
        val cellRadiusFraction: Float,
        val useDotMatrixNumbers: Boolean = false,
        val dotCornerMotif: Boolean = false,
        val useGlassRim: Boolean = false,
        val useBentoTile: Boolean = false,
    )

    data class Archetype(val badge: String, val subtitle: String)

    fun archetype(stats: Stats): Archetype {
        val total = stats.total.coerceAtLeast(1)
        val sat = stats.weekdayTotals.getOrElse(5) { 0 }
        val sun = stats.weekdayTotals.getOrElse(6) { 0 }
        val weekendShare = (sat + sun).toFloat() / total
        val activeShare = stats.activeDays.toFloat() / stats.trackedDays.coerceAtLeast(1)
        val bestCount = stats.bestDay?.count ?: 0
        val peakMonth = stats.months.maxByOrNull { it.second }?.first?.month
            ?.getDisplayName(TextStyle.SHORT, Locale.getDefault()) ?: ""
        val peakNote = if (peakMonth.isNotBlank()) " · Peak in $peakMonth" else ""
        val badge = when {
            stats.longestStreak >= 100 -> "THE STREAKER"
            weekendShare >= 0.35f -> "WEEKEND WARRIOR"
            weekendShare <= 0.10f && stats.activeDays >= 40 -> "THE 9-TO-5ER"
            stats.averagePerActiveDay > 0 && bestCount >= stats.averagePerActiveDay * 8 -> "THE SPRINTER"
            activeShare >= 0.70f -> "THE METRONOME"
            else -> "THE BUILDER"
        }
        return Archetype(badge, "Shipped ${NumberFormat.getIntegerInstance().format(stats.activeDays)} days$peakNote")
    }

    /** Renders, saves and opens the share sheet. Returns false if anything went wrong. */
    suspend fun share(
        context: Context,
        data: UserData,
        avatar: Bitmap?,
        design: WidgetDesign,
        numberFont: NumberFont = NumberFont.SYSTEM,
        config: ShareConfig = ShareConfig(),
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): Boolean {
        val type = config.exportType
        val file = runCatching {
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val out = File(dir, "my-github-year.${type.ext}")
            when (type) {
                ExportType.PNG -> {
                    val bmp = withContext(Dispatchers.Default) { render(context, data, avatar, design, numberFont, config, 1f) }
                    withContext(Dispatchers.IO) {
                        out.outputStream().use { check(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                        bmp.recycle()
                    }
                }
                ExportType.GIF -> withContext(Dispatchers.Default) {
                    ShareGifEncoder.encodeGif(
                        outputFile = out,
                        width = config.format.width,
                        height = config.format.height,
                        onProgress = onProgress,
                    ) { canvas, progress ->
                        drawFrame(canvas, context, data, avatar, design, numberFont, config, progress)
                    }
                }
                ExportType.MP4 -> withContext(Dispatchers.Default) {
                    ShareVideoEncoder.encodeMp4(
                        outputFile = out,
                        width = config.format.width,
                        height = config.format.height,
                        onProgress = onProgress,
                    ) { canvas, progress ->
                        drawFrame(canvas, context, data, avatar, design, numberFont, config, progress)
                    }
                }
            }
            out
        }.getOrNull() ?: return false

        return runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val stats = Stats.from(data.contributions)
            val total = NumberFormat.getIntegerInstance().format(stats.total)
            val arch = archetype(stats)
            val caption = "My year on GitHub: $total contributions · ${stats.activeDays} active days · ${arch.badge}"
            val send = Intent(Intent.ACTION_SEND).apply {
                this.type = type.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, caption)
                clipData = ClipData.newRawUri(null, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(send, "Share your year")
            if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        }.isSuccess
    }

    fun render(
        context: Context,
        data: UserData,
        avatar: Bitmap?,
        design: WidgetDesign,
        numberFont: NumberFont = NumberFont.SYSTEM,
        config: ShareConfig = ShareConfig(),
        progress: Float = 1f,
    ): Bitmap {
        val w = config.format.width
        val h = config.format.height
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        drawFrame(Canvas(bmp), context, data, avatar, design, numberFont, config, progress)
        return bmp
    }

    /** Deterministic single-frame renderer shared by live preview, PNG, GIF, and MP4. */
    fun drawFrame(
        c: Canvas,
        context: Context,
        data: UserData,
        avatar: Bitmap?,
        design: WidgetDesign,
        numberFont: NumberFont = NumberFont.SYSTEM,
        config: ShareConfig = ShareConfig(),
        progress: Float = 1f,
    ) {
        val w = config.format.width
        val h = config.format.height
        val save = c.save()
        if (c.width != w || c.height != h) {
            c.scale(c.width.toFloat() / w, c.height.toFloat() / h)
        }
        val p = progress.coerceIn(0f, 1f)
        // 0..0.68 = reveal/motion pass, 0.68..1.0 = crisp readable hold
        val reveal = (p / 0.68f).coerceIn(0f, 1f)
        val eased = 1f - (1f - reveal) * (1f - reveal) * (1f - reveal)
        val theme = resolveTheme(context, design, config.template)
        val stats = Stats.from(data.contributions)
        val numbers = NumberFormat.getIntegerInstance()
        val font = if (theme.useDotMatrixNumbers) NumberFont.DOT_MATRIX else numberFont
        val bold = { weight: Int -> NumberFont.typeface(context, font, weight) }

        // 1. Background + restrained accent halo
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h.toFloat(), theme.bgTop, theme.bgBottom, Shader.TileMode.CLAMP)
        })
        if (config.template != ShareTemplate.NOTHING_OS && config.template != ShareTemplate.LINEAR_AMOLED) {
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    w * 0.78f, h * 0.42f, maxOf(w, h) * 0.62f,
                    ColorUtils.setAlphaComponent(theme.accent, if (theme.isDark) 42 else 30),
                    0x00000000, Shader.TileMode.CLAMP,
                )
            })
        }
        if (theme.dotCornerMotif) {
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ColorUtils.setAlphaComponent(theme.textPrimary, 64)
            }
            for (row in 0..2) {
                for (col in 0..(2 - row)) {
                    c.drawCircle(w - 64f - col * 18f, 64f + row * 18f, 4f, dotPaint)
                }
            }
        }

        val isWide = config.format == ShareFormat.WIDE
        val isStory = config.format == ShareFormat.STORY
        val pad = if (isWide) 68f else 72f
        val topOffset = if (isStory) 160f else if (isWide) 52f else 76f
        val bottomPad = if (isStory) 150f else if (isWide) 48f else 64f

        val login = data.profile?.login ?: data.contributions.username
        val name = data.profile?.displayName ?: login

        // 2. Top identity bar
        var cursorY = topOffset
        val eyebrow = "${Year.now().value} IN COMMITS"
        val eyebrowPaint = text(if (isWide) 22f else 24f, theme.textSecondary, mono = true).apply {
            letterSpacing = 0.14f
        }
        if (config.showProfile) {
            val avSize = if (isWide) 76f else 88f
            drawAvatar(c, avatar, name, pad, cursorY, avSize, theme.accent, theme.textPrimary)
            val tx = pad + avSize + 24f
            val eyebrowW = eyebrowPaint.measureText(eyebrow)
            val maxNameW = (w - pad - eyebrowW - 24f - tx).coerceAtLeast(120f)
            val nameP = text(if (isWide) 34f else 38f, theme.textPrimary, bold = true)
            val loginP = text(if (isWide) 24f else 26f, theme.textSecondary)
            c.drawText(ellipsize(name, nameP, maxNameW), tx, cursorY + avSize * 0.44f, nameP)
            c.drawText(ellipsize("@$login", loginP, maxNameW), tx, cursorY + avSize * 0.84f, loginP)
            c.drawText(eyebrow, w - pad - eyebrowW, cursorY + avSize * 0.56f, eyebrowPaint)
            cursorY += avSize + (if (isWide) 36f else 56f)
        } else {
            c.drawText(eyebrow, pad, cursorY + 26f, eyebrowPaint)
            cursorY += if (isWide) 52f else 72f
        }

        // 3. Hero number + Archetype badge (animated roll-up when p < 0.68)
        val animTotal = if (p < 0.99f) (stats.total * eased).toInt() else stats.total
        val animStreak = if (p < 0.99f) (stats.longestStreak * eased).toInt() else stats.longestStreak
        val animActive = if (p < 0.99f) (stats.activeDays * eased).toInt() else stats.activeDays
        val (heroNum, heroLabel) = when (config.headline) {
            ShareHeadline.TOTAL -> numbers.format(animTotal) to if (stats.total == 1) "contribution" else "contributions"
            ShareHeadline.STREAK -> "${numbers.format(animStreak)}d" to "longest streak"
            ShareHeadline.ACTIVE_DAYS -> numbers.format(animActive) to "active days"
        }
        val heroSize = if (isWide) 136f else if (isStory) 196f else 176f
        val heroPaint = numberPaint(heroSize, theme.textPrimary, bold(800)).apply { letterSpacing = -0.03f }
        cursorY += heroSize * 0.84f
        c.drawText(heroNum, pad - 4f, cursorY, heroPaint)

        val subPaint = text(if (isWide) 34f else 42f, theme.textSecondary)
        if (isWide) {
            val heroW = heroPaint.measureText(heroNum)
            c.drawText(heroLabel, pad + heroW + 24f, cursorY - 12f, subPaint)
        } else {
            cursorY += 56f
            c.drawText(heroLabel, pad, cursorY, subPaint)
        }

        if (config.showArchetype) {
            val arch = archetype(stats)
            cursorY += if (isWide) 28f else 38f
            val badgePaint = text(if (isWide) 22f else 24f, theme.accent, bold = true, mono = true).apply {
                letterSpacing = 0.08f
            }
            val bw = badgePaint.measureText(arch.badge) + 44f
            val bh = if (isWide) 46f else 52f
            val pill = RectF(pad, cursorY, pad + bw, cursorY + bh)
            c.drawRoundRect(pill, bh / 2f, bh / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ColorUtils.setAlphaComponent(theme.accent, if (theme.isDark) 28 else 24)
            })
            c.drawRoundRect(pill, bh / 2f, bh / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = ColorUtils.setAlphaComponent(theme.accent, 140)
            })
            c.drawText(arch.badge, pill.left + 22f, pill.centerY() + badgePaint.textSize * 0.35f, badgePaint)
            val noteP = text(if (isWide) 24f else 28f, theme.textSecondary)
            c.drawText(
                ellipsize(arch.subtitle, noteP, (w - pad - pill.right - 20f).coerceAtLeast(80f)),
                pill.right + 20f,
                pill.centerY() + noteP.textSize * 0.35f,
                noteP,
            )
            cursorY += bh + (if (isWide) 28f else 44f)
        } else {
            cursorY += if (isWide) 28f else 44f
        }

        // 4. Full-bleed Heatmap (optional glass/bento tile)
        val graphH = if (isWide) 220f else if (isStory) 340f else 260f
        val graphRect = RectF(pad, cursorY, w - pad, cursorY + graphH)
        if (theme.useBentoTile || theme.useGlassRim) {
            drawStyledTile(c, graphRect, 32f, theme)
        }
        val graphInner = if (theme.useBentoTile || theme.useGlassRim) {
            RectF(graphRect.left + 28f, graphRect.top + 24f, graphRect.right - 28f, graphRect.bottom - 24f)
        } else {
            graphRect
        }
        GraphPainter.draw(
            c,
            graphInner,
            data.contributions.days,
            GraphPainter.Spec(
                levels = theme.levels,
                radiusFraction = theme.cellRadiusFraction,
                weekStartsMonday = design.weekStartsMonday,
                weeks = 53,
                maxCellPx = 42f,
                monthLabelPaint = text(22f, theme.textSecondary),
                monthLabelHeightPx = 38f,
            ),
        )
        cursorY = graphRect.bottom + 24f

        // Peak-day callout
        if (config.showPeakCallout && stats.bestDay != null) {
            val shortDate = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
            val peakText = "Peak day · ${stats.bestDay.date.format(shortDate)} · ${numbers.format(stats.bestDay.count)} contributions"
            val dotR = 7f
            c.drawCircle(pad + dotR, cursorY + 14f, dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accent })
            c.drawText(peakText, pad + dotR * 2 + 14f, cursorY + 22f, text(24f, theme.textSecondary, mono = true))
            cursorY += 54f
        } else {
            cursorY += 16f
        }

        // 5. Three-column hairline stat strip
        if (config.showStatsStrip) {
            val peakMonth = stats.months.maxByOrNull { it.second }?.first?.month
                ?.getDisplayName(TextStyle.SHORT, Locale.getDefault()) ?: "—"
            val busiestDay = stats.busiestWeekday?.getDisplayName(TextStyle.SHORT, Locale.getDefault()) ?: "—"
            val stripItems = listOf(
                "${numbers.format(stats.longestStreak)}d" to "Longest streak",
                peakMonth to "Peak month",
                busiestDay to "Most active",
            )
            val stripTop = cursorY + (if (isStory) 40f else 12f)
            val stripH = if (isWide) 112f else 136f
            val colW = (w - 2 * pad) / 3f
            val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.tileBorder
                strokeWidth = 2f
            }
            val valP = numberPaint(if (isWide) 52f else 62f, theme.textPrimary, bold(700))
            val capP = text(if (isWide) 22f else 26f, theme.textSecondary)
            stripItems.forEachIndexed { idx, (value, caption) ->
                val x = pad + idx * colW + (if (idx > 0) 24f else 0f)
                if (idx > 0) {
                    val dx = pad + idx * colW
                    c.drawLine(dx, stripTop + 12f, dx, stripTop + stripH - 12f, divPaint)
                }
                c.drawText(value, x, stripTop + valP.textSize * 0.95f, valP)
                c.drawText(caption, x, stripTop + valP.textSize + 36f, capP)
            }
        }

        // 6. Minimal branding footer
        if (config.showBranding) {
            val footY = h - bottomPad
            val footP = text(24f, theme.textSecondary, mono = true)
            c.drawText("GH Widgets", pad, footY, footP)
            val handle = "github.com/$login"
            c.drawText(handle, w - pad - footP.measureText(handle), footY, footP)
        }

        // 7. Signature template motion overlay (only when animating, p < 0.99f)
        if (p < 0.99f) {
            drawMotionAccent(c, w.toFloat(), h.toFloat(), graphRect, p, config.template, theme)
        }

        c.restoreToCount(save)
    }

    private fun drawMotionAccent(
        c: Canvas,
        w: Float,
        h: Float,
        graphRect: RectF,
        p: Float,
        template: ShareTemplate,
        theme: PosterTheme,
    ) {
        when (template) {
            ShareTemplate.NOTHING_OS -> {
                // 12fps quantized LED flicker + red status dot breathe
                val step = (p * 44f).toInt()
                val flickerAlpha = if (step % 7 == 0 && p < 0.55f) 42 else 0
                if (flickerAlpha > 0) {
                    c.drawRect(graphRect, Paint().apply { color = ColorUtils.setAlphaComponent(Color.BLACK, flickerAlpha) })
                }
                val pulse = (0.5f + 0.5f * kotlin.math.sin(p * Math.PI * 4.0)).toFloat()
                c.drawCircle(w - 64f, 64f, 7f + pulse * 3f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ColorUtils.setAlphaComponent(0xFFD71921.toInt(), (140 + pulse * 115).toInt())
                })
            }
            ShareTemplate.LINEAR_AMOLED -> {
                // Crisp 2px laser scanline sweeping across the heatmap
                val sweep = (p / 0.68f).coerceIn(0f, 1f)
                if (sweep < 1f) {
                    val x = graphRect.left + graphRect.width() * sweep
                    val beam = RectF(x - 64f, graphRect.top, x + 2f, graphRect.bottom)
                    c.drawRect(beam, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(beam.left, 0f, beam.right, 0f, 0x00000000, ColorUtils.setAlphaComponent(theme.accent, 110), Shader.TileMode.CLAMP)
                    })
                    c.drawLine(x, graphRect.top, x, graphRect.bottom, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = 0xCCFFFFFF.toInt()
                        strokeWidth = 2f
                    })
                }
            }
            ShareTemplate.LIQUID_GLASS -> {
                // Diagonal 30° specular light sweep across the frosted card
                val sweep = (p / 0.68f).coerceIn(0f, 1f)
                if (sweep < 1f) {
                    val cx = graphRect.left - 180f + (graphRect.width() + 360f) * sweep
                    val band = RectF(cx - 120f, graphRect.top, cx + 120f, graphRect.bottom)
                    val clip = c.save()
                    c.clipRect(graphRect)
                    c.drawRect(band, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(band.left, band.top, band.right, band.bottom, intArrayOf(0x00FFFFFF, 0x38FFFFFF, 0x00FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
                    })
                    c.restoreToCount(clip)
                }
            }
            else -> {
                // Soft brightness wave sweeping across the heatmap
                val sweep = (p / 0.68f).coerceIn(0f, 1f)
                if (sweep < 1f) {
                    val cx = graphRect.left + graphRect.width() * sweep
                    val band = RectF(cx - 140f, graphRect.top, cx + 140f, graphRect.bottom)
                    val clip = c.save()
                    c.clipRect(graphRect)
                    c.drawRect(band, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = LinearGradient(band.left, 0f, band.right, 0f, intArrayOf(0x00FFFFFF, ColorUtils.setAlphaComponent(theme.accent, 48), 0x00FFFFFF), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
                    })
                    c.restoreToCount(clip)
                }
            }
        }
    }

    private fun resolveTheme(context: Context, design: WidgetDesign, template: ShareTemplate): PosterTheme {
        val isLight = template == ShareTemplate.CLEAN_LIGHT
        val palette = Palettes.colors(
            context,
            design.copy(background = if (isLight) Background.LIGHT else Background.DARK, opacity = 100),
            dark = !isLight,
        )
        return when (template) {
            ShareTemplate.EDITORIAL_DARK -> PosterTheme(
                bgTop = 0xFF0B0D14.toInt(),
                bgBottom = 0xFF121622.toInt(),
                tileBg = 0xFF161B28.toInt(),
                tileBorder = 0xFF272E42.toInt(),
                textPrimary = 0xFFF6F7FB.toInt(),
                textSecondary = 0xFF9AA3B8.toInt(),
                accent = palette.accent,
                levels = palette.levels,
                isDark = true,
                cellRadiusFraction = design.cellShape.radiusFraction,
            )
            ShareTemplate.NOTHING_OS -> PosterTheme(
                bgTop = 0xFF0E0E0E.toInt(),
                bgBottom = 0xFF141414.toInt(),
                tileBg = 0xFF1A1A1A.toInt(),
                tileBorder = 0xFF2E2E2E.toInt(),
                textPrimary = 0xFFF5F5F5.toInt(),
                textSecondary = 0xFFA0A0A0.toInt(),
                accent = 0xFFD71921.toInt(),
                levels = intArrayOf(0xFF242424.toInt(), 0xFF5A5A5A.toInt(), 0xFF8C8C8C.toInt(), 0xFFC0C0C0.toInt(), 0xFFF5F5F5.toInt()),
                isDark = true,
                cellRadiusFraction = 0.5f,
                useDotMatrixNumbers = true,
                dotCornerMotif = true,
            )
            ShareTemplate.LINEAR_AMOLED -> PosterTheme(
                bgTop = Color.BLACK,
                bgBottom = Color.BLACK,
                tileBg = 0xFF0C0E0D.toInt(),
                tileBorder = 0x33FFFFFF,
                textPrimary = 0xFFF4F5F4.toInt(),
                textSecondary = 0xFFA4ADA7.toInt(),
                accent = 0xFF2ECC71.toInt(),
                levels = intArrayOf(0xFF151C18.toInt(), 0xFF123923.toInt(), 0xFF17613A.toInt(), 0xFF209351.toInt(), 0xFF2ECC71.toInt()),
                isDark = true,
                cellRadiusFraction = 0.22f,
            )
            ShareTemplate.LIQUID_GLASS -> PosterTheme(
                bgTop = 0xFF0E1624.toInt(),
                bgBottom = 0xFF182438.toInt(),
                tileBg = 0x52FFFFFF,
                tileBorder = 0x66FFFFFF,
                textPrimary = 0xFFFFFFFF.toInt(),
                textSecondary = 0xFFD0DCF0.toInt(),
                accent = palette.accent,
                levels = palette.levels,
                isDark = true,
                cellRadiusFraction = 0.32f,
                useGlassRim = true,
            )
            ShareTemplate.MD3E_BENTO -> PosterTheme(
                bgTop = ColorUtils.blendARGB(0xFF14161A.toInt(), palette.accent, 0.08f),
                bgBottom = ColorUtils.blendARGB(0xFF1A1D24.toInt(), palette.accent, 0.12f),
                tileBg = ColorUtils.blendARGB(0xFF22262E.toInt(), palette.accent, 0.10f),
                tileBorder = 0x26FFFFFF,
                textPrimary = 0xFFF3EFF7.toInt(),
                textSecondary = 0xFFC5C0CA.toInt(),
                accent = palette.accent,
                levels = palette.levels,
                isDark = true,
                cellRadiusFraction = 0.34f,
                useBentoTile = true,
            )
            ShareTemplate.CLEAN_LIGHT -> PosterTheme(
                bgTop = 0xFFF7F8FA.toInt(),
                bgBottom = 0xFFECEFF4.toInt(),
                tileBg = 0xFFFFFFFF.toInt(),
                tileBorder = 0xFFD9DFE8.toInt(),
                textPrimary = 0xFF141A24.toInt(),
                textSecondary = 0xFF566275.toInt(),
                accent = palette.accent,
                levels = palette.levels,
                isDark = false,
                cellRadiusFraction = design.cellShape.radiusFraction,
                useBentoTile = true,
            )
        }
    }

    private fun drawStyledTile(c: Canvas, r: RectF, radius: Float, theme: PosterTheme) {
        c.drawRoundRect(r, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.tileBg })
        if (theme.useGlassRim) {
            c.drawRoundRect(r, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2.5f
                shader = LinearGradient(r.left, r.top, r.right, r.bottom, 0xCCFFFFFF.toInt(), 0x22FFFFFF, Shader.TileMode.CLAMP)
            })
        } else {
            c.drawRoundRect(r, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = theme.tileBorder
            })
        }
    }

    private fun text(size: Float, color: Int, bold: Boolean = false, mono: Boolean = false) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = when {
                mono -> Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
                bold -> Typeface.create("sans-serif", Typeface.BOLD)
                else -> Typeface.create("sans-serif", Typeface.NORMAL)
            }
        }

    private fun numberPaint(size: Float, color: Int, face: Typeface) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = face
        }

    private fun ellipsize(s: String, paint: TextPaint, maxWidth: Float) =
        TextUtils.ellipsize(s, paint, maxWidth, TextUtils.TruncateAt.END).toString()

    private fun drawAvatar(c: Canvas, avatar: Bitmap?, name: String, x: Float, y: Float, size: Float, accent: Int, fg: Int) {
        val cx = x + size / 2f
        val cy = y + size / 2f
        if (avatar != null) {
            val shader = BitmapShader(avatar, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val m = Matrix()
            val scale = maxOf(size / avatar.width, size / avatar.height)
            m.setScale(scale, scale)
            m.postTranslate(x + (size - avatar.width * scale) / 2f, y + (size - avatar.height * scale) / 2f)
            shader.setLocalMatrix(m)
            c.drawCircle(cx, cy, size / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader })
        } else {
            c.drawCircle(cx, cy, size / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ColorUtils.setAlphaComponent(accent, 42)
            })
            val letter = (name.firstOrNull()?.uppercaseChar() ?: 'G').toString()
            val p = text(size * 0.44f, fg, bold = true).apply { textAlign = Paint.Align.CENTER }
            c.drawText(letter, cx, cy - (p.ascent() + p.descent()) / 2f, p)
        }
        c.drawCircle(cx, cy, size / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = ColorUtils.setAlphaComponent(accent, 180)
        })
    }
}
