package com.example.githubwidget.ui.stats

import android.app.Activity
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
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
import com.example.githubwidget.design.CellShape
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
    ALPINE("Alpine"),
    ORBIT("Orbit"),
    SPEEDWAY("Speedway"),
    VINYL("Vinyl"),
    LETTERPRESS("Letterpress"),
    PULSE("Pulse"),
    STORY_RIBBON("Story Ribbon"),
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

enum class TwinkleSpeed(val label: String, val cycles: Float) {
    OFF("Off", 0f),
    SLOW("Slow", 1f),
    MEDIUM("Medium", 2f),
    FAST("Fast", 4f),
}

enum class DotAnimation(val label: String) {
    TWINKLE("Twinkle"),
    WAVE("Wave"),
    PULSE("Pulse"),
    CASCADE("Cascade"),
    SPARKLE("Sparkle"),
}

enum class ShareBgPreset(val label: String, val top: Int?, val bottom: Int?, val light: Boolean = false) {
    AUTO("Auto", null, null),
    OBSIDIAN("Obsidian", 0xFF090B10.toInt(), 0xFF151C2C.toInt()),
    EMERALD("Emerald", 0xFF061611.toInt(), 0xFF0E2C22.toInt()),
    VIOLET("Violet", 0xFF120A24.toInt(), 0xFF241240.toInt()),
    OCEAN("Ocean", 0xFF071426.toInt(), 0xFF0F2A4A.toInt()),
    CRIMSON("Crimson", 0xFF1D0A11.toInt(), 0xFF361220.toInt()),
    AMOLED("AMOLED", 0xFF000000.toInt(), 0xFF000000.toInt()),
    LIGHT("Light", 0xFFF7F8FA.toInt(), 0xFFE6EBF2.toInt(), light = true),
}

data class ShareConfig(
    val template: ShareTemplate = ShareTemplate.EDITORIAL_DARK,
    val format: ShareFormat = ShareFormat.POST,
    val headline: ShareHeadline = ShareHeadline.TOTAL,
    val exportType: ExportType = ExportType.PNG,
    val bgPreset: ShareBgPreset = ShareBgPreset.AUTO,
    val dotPaletteId: String? = null,
    val numberFont: NumberFont? = null,
    val cellShape: CellShape? = null,
    val twinkleSpeed: TwinkleSpeed = TwinkleSpeed.MEDIUM,
    val dotAnimation: DotAnimation = DotAnimation.TWINKLE,
    val showProfile: Boolean = true,
    val showArchetype: Boolean = true,
    val showPeakCallout: Boolean = true,
    val showStatsStrip: Boolean = true,
    val showBranding: Boolean = true,
) {
    fun save(context: Context) {
        context.getSharedPreferences("share_studio_prefs", Context.MODE_PRIVATE).edit()
            .putString("template", template.name)
            .putString("format", format.name)
            .putString("headline", headline.name)
            .putString("exportType", exportType.name)
            .putString("bgPreset", bgPreset.name)
            .putString("dotPaletteId", dotPaletteId)
            .putString("numberFont", numberFont?.name)
            .putString("cellShape", cellShape?.name)
            .putString("twinkleSpeed", twinkleSpeed.name)
            .putString("dotAnimation", dotAnimation.name)
            .putBoolean("showProfile", showProfile)
            .putBoolean("showArchetype", showArchetype)
            .putBoolean("showPeakCallout", showPeakCallout)
            .putBoolean("showStatsStrip", showStatsStrip)
            .putBoolean("showBranding", showBranding)
            .apply()
    }

    companion object {
        fun load(context: Context, fallbackFont: NumberFont, fallbackShape: CellShape): ShareConfig {
            val p = context.getSharedPreferences("share_studio_prefs", Context.MODE_PRIVATE)
            return ShareConfig(
                template = ShareTemplate.entries.firstOrNull { it.name == p.getString("template", null) } ?: ShareTemplate.EDITORIAL_DARK,
                format = ShareFormat.entries.firstOrNull { it.name == p.getString("format", null) } ?: ShareFormat.POST,
                headline = ShareHeadline.entries.firstOrNull { it.name == p.getString("headline", null) } ?: ShareHeadline.TOTAL,
                exportType = ExportType.entries.firstOrNull { it.name == p.getString("exportType", null) } ?: ExportType.PNG,
                bgPreset = ShareBgPreset.entries.firstOrNull { it.name == p.getString("bgPreset", null) } ?: ShareBgPreset.AUTO,
                dotPaletteId = p.getString("dotPaletteId", null),
                numberFont = NumberFont.entries.firstOrNull { it.name == p.getString("numberFont", null) } ?: fallbackFont,
                cellShape = CellShape.entries.firstOrNull { it.name == p.getString("cellShape", null) } ?: fallbackShape,
                twinkleSpeed = TwinkleSpeed.entries.firstOrNull { it.name == p.getString("twinkleSpeed", null) } ?: TwinkleSpeed.MEDIUM,
                dotAnimation = DotAnimation.entries.firstOrNull { it.name == p.getString("dotAnimation", null) } ?: DotAnimation.TWINKLE,
                showProfile = p.getBoolean("showProfile", true),
                showArchetype = p.getBoolean("showArchetype", true),
                showPeakCallout = p.getBoolean("showPeakCallout", true),
                showStatsStrip = p.getBoolean("showStatsStrip", true),
                showBranding = p.getBoolean("showBranding", true),
            )
        }
    }
}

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

    /** Saves the rendered PNG, GIF, or MP4 directly to the device's Pictures or Movies gallery. */
    suspend fun saveToGallery(
        context: Context,
        data: UserData,
        avatar: Bitmap?,
        design: WidgetDesign,
        numberFont: NumberFont = NumberFont.SYSTEM,
        config: ShareConfig = ShareConfig(),
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): Boolean {
        val type = config.exportType
        val tempFile = runCatching {
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            val out = File(dir, "gh-widgets-${System.currentTimeMillis()}.${type.ext}")
            when (type) {
                ExportType.PNG -> {
                    val bmp = withContext(Dispatchers.Default) { render(context, data, avatar, design, numberFont, config, 1f) }
                    withContext(Dispatchers.IO) {
                        out.outputStream().use { check(bmp.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                        bmp.recycle()
                    }
                }
                ExportType.GIF -> withContext(Dispatchers.Default) {
                    ShareGifEncoder.encodeGif(out, config.format.width, config.format.height, onProgress = onProgress) { canvas, progress ->
                        drawFrame(canvas, context, data, avatar, design, numberFont, config, progress)
                    }
                }
                ExportType.MP4 -> withContext(Dispatchers.Default) {
                    ShareVideoEncoder.encodeMp4(out, config.format.width, config.format.height, onProgress = onProgress) { canvas, progress ->
                        drawFrame(canvas, context, data, avatar, design, numberFont, config, progress)
                    }
                }
            }
            out
        }.getOrNull() ?: return false

        return withContext(Dispatchers.IO) {
            runCatching {
                val isVideo = type == ExportType.MP4
                val collection = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, "gh-widgets-${System.currentTimeMillis()}.${type.ext}")
                    put(MediaStore.MediaColumns.MIME_TYPE, type.mimeType)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val rel = if (isVideo) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES
                        put(MediaStore.MediaColumns.RELATIVE_PATH, "$rel/GH Widgets")
                    }
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(collection, values) ?: return@runCatching false
                resolver.openOutputStream(uri)?.use { out ->
                    tempFile.inputStream().use { it.copyTo(out) }
                } ?: return@runCatching false
                true
            }.getOrDefault(false).also { tempFile.delete() }
        }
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
                    val bmp = withContext(Dispatchers.Default) {
                        render(context, data, avatar, design, numberFont, config, 1f, exportScale = 2f)
                    }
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
        exportScale: Float = 1f,
    ): Bitmap {
        val w = (config.format.width * exportScale).toInt().coerceAtLeast(1)
        val h = (config.format.height * exportScale).toInt().coerceAtLeast(1)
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
        targetWidth: Float = c.width.toFloat(),
        targetHeight: Float = c.height.toFloat(),
    ) {
        val w = config.format.width
        val h = config.format.height
        val save = c.save()
        if (targetWidth != w.toFloat() || targetHeight != h.toFloat()) {
            c.scale(targetWidth / w.toFloat(), targetHeight / h.toFloat())
        }
        val p = progress.coerceIn(0f, 1f)
        val theme = resolveTheme(context, design, config.template, config.cellShape, config.bgPreset, config.dotPaletteId)
        val stats = Stats.from(data.contributions)
        val numbers = NumberFormat.getIntegerInstance()
        val chosenFont = config.numberFont ?: if (theme.useDotMatrixNumbers) NumberFont.DOT_MATRIX else numberFont
        val bold = { weight: Int -> NumberFont.typeface(context, chosenFont, weight) }

        if (config.template == ShareTemplate.VINYL || config.template == ShareTemplate.LETTERPRESS ||
            config.template == ShareTemplate.PULSE || config.template == ShareTemplate.ALPINE ||
            config.template == ShareTemplate.ORBIT || config.template == ShareTemplate.SPEEDWAY
        ) {
            drawPoster(c, data, avatar, design, config, theme, stats, numbers, bold, p)
            c.restoreToCount(save)
            return
        }

        if (config.template == ShareTemplate.STORY_RIBBON) {
            drawStoryRibbon(c, w, h, data, avatar, stats, numbers, bold, theme, config, p)
            c.restoreToCount(save)
            return
        }

        // 1. Background + subtle drifting ambient aurora when animating
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h.toFloat(), theme.bgTop, theme.bgBottom, Shader.TileMode.CLAMP)
        })
        val angle = if (p < 0.999f) p * Math.PI * 2.0 else 0.0
        val orbX = w * (0.76f + 0.14f * kotlin.math.cos(angle).toFloat())
        val orbY = h * (0.40f + 0.12f * kotlin.math.sin(angle).toFloat())
        if (config.template != ShareTemplate.NOTHING_OS && config.template != ShareTemplate.LINEAR_AMOLED || config.bgPreset != ShareBgPreset.AUTO) {
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    orbX, orbY, maxOf(w, h) * 0.62f,
                    ColorUtils.setAlphaComponent(theme.accent, if (theme.isDark) 50 else 34),
                    0x00000000, Shader.TileMode.CLAMP,
                )
            })
        }
        if (p < 0.999f) {
            val orb2X = w * (0.24f - 0.12f * kotlin.math.sin(angle).toFloat())
            val orb2Y = h * (0.72f + 0.10f * kotlin.math.cos(angle).toFloat())
            c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    orb2X, orb2Y, maxOf(w, h) * 0.48f,
                    ColorUtils.setAlphaComponent(theme.accent, if (theme.isDark) 34 else 22),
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
        val isSquare = config.format == ShareFormat.SQUARE
        val pad = if (isWide) 64f else 72f
        val topOffset = if (isStory) 140f else if (isWide) 42f else if (isSquare) 52f else 76f
        val bottomPad = if (isStory) 120f else if (isWide) 34f else if (isSquare) 44f else 64f

        val login = data.profile?.login ?: data.contributions.username
        val name = data.profile?.displayName ?: login

        // 2. Top identity bar
        var cursorY = topOffset
        val eyebrow = "${Year.now().value} IN COMMITS"
        val eyebrowPaint = text(if (isWide) 22f else 24f, theme.textSecondary, mono = true).apply {
            letterSpacing = 0.14f
        }
        if (config.showProfile) {
            val avSize = if (isWide) 68f else 88f
            drawAvatar(c, avatar, name, pad, cursorY, avSize, theme.accent, theme.textPrimary)
            val tx = pad + avSize + 24f
            val eyebrowW = eyebrowPaint.measureText(eyebrow)
            val maxNameW = (w - pad - eyebrowW - 24f - tx).coerceAtLeast(120f)
            val nameP = text(if (isWide) 32f else 38f, theme.textPrimary, bold = true)
            val loginP = text(if (isWide) 22f else 26f, theme.textSecondary)
            c.drawText(ellipsize(name, nameP, maxNameW), tx, cursorY + avSize * 0.44f, nameP)
            c.drawText(ellipsize("@$login", loginP, maxNameW), tx, cursorY + avSize * 0.84f, loginP)
            c.drawText(eyebrow, w - pad - eyebrowW, cursorY + avSize * 0.56f, eyebrowPaint)
            cursorY += avSize + (if (isWide) 24f else if (isStory) 72f else 52f)
        } else {
            c.drawText(eyebrow, pad, cursorY + 26f, eyebrowPaint)
            cursorY += if (isWide) 44f else 72f
        }

        // 3. Hero number + Archetype badge
        val (heroNum, heroLabel) = when (config.headline) {
            ShareHeadline.TOTAL -> numbers.format(stats.total) to if (stats.total == 1) "contribution" else "contributions"
            ShareHeadline.STREAK -> "${numbers.format(stats.longestStreak)}d" to "longest streak"
            ShareHeadline.ACTIVE_DAYS -> numbers.format(stats.activeDays) to "active days"
        }
        val heroSize = if (isWide) 114f else if (isSquare) 130f else if (isStory) 192f else 172f
        val heroPaint = numberPaint(heroSize, theme.textPrimary, bold(800)).apply { letterSpacing = -0.03f }
        cursorY += heroSize * 0.84f
        c.drawText(heroNum, pad - 4f, cursorY, heroPaint)

        val subPaint = text(if (isWide || isSquare) 30f else 42f, theme.textSecondary)
        if (isWide || isSquare) {
            val heroW = heroPaint.measureText(heroNum)
            c.drawText(heroLabel, pad + heroW + 22f, cursorY - 10f, subPaint)
        } else {
            cursorY += 54f
            c.drawText(heroLabel, pad, cursorY, subPaint)
        }

        if (config.showArchetype) {
            val arch = archetype(stats)
            cursorY += if (isWide) 20f else 36f
            val badgePaint = text(if (isWide) 20f else 24f, theme.accent, bold = true, mono = true).apply {
                letterSpacing = 0.08f
            }
            val bw = badgePaint.measureText(arch.badge) + 44f
            val bh = if (isWide) 42f else 52f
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
            val noteP = text(if (isWide) 22f else 28f, theme.textSecondary)
            c.drawText(
                ellipsize(arch.subtitle, noteP, (w - pad - pill.right - 20f).coerceAtLeast(80f)),
                pill.right + 20f,
                pill.centerY() + noteP.textSize * 0.35f,
                noteP,
            )
            cursorY += bh + (if (isWide) 20f else 36f)
        } else {
            cursorY += if (isWide) 20f else 36f
        }

        // Compute bottom anchors so 9:16, 4:5, 1:1, and 16:9 all have balanced vertical rhythm
        val footY = h - bottomPad
        val stripH = if (isWide) 96f else 136f
        val stripBottom = if (config.showBranding) footY - (if (isWide) 32f else if (isStory) 76f else 48f) else footY
        val stripTop = if (config.showStatsStrip) stripBottom - stripH else stripBottom

        // 4. Full-bleed Heatmap (optional glass/bento tile) sized to fill width cleanly
        val tilePadX = if (theme.useBentoTile || theme.useGlassRim) 28f else 0f
        val tilePadY = if (theme.useBentoTile || theme.useGlassRim) 24f else 0f
        val availGraphW = (w - 2 * pad) - 2 * tilePadX
        val naturalCell = availGraphW / (53f + 52f * GraphPainter.GAP)
        val monthH = if (isWide) 34f else 38f
        val naturalGraphH = monthH + 7f * naturalCell + 6f * naturalCell * GraphPainter.GAP + 2 * tilePadY
        val peakH = if (config.showPeakCallout && stats.bestDay != null) (if (isWide) 42f else 54f) else 0f
        val middleAvail = (stripTop - cursorY - peakH - (if (isWide) 16f else 32f)).coerceAtLeast(140f)
        val graphH = minOf(naturalGraphH, middleAvail)
        val graphBlockH = graphH + peakH
        val graphTop = if (isStory) {
            cursorY + ((stripTop - cursorY - graphBlockH) * 0.45f).coerceAtLeast(16f)
        } else {
            cursorY + ((stripTop - cursorY - graphBlockH) * 0.42f).coerceAtLeast(8f)
        }
        val graphRect = RectF(pad, graphTop, w - pad, graphTop + graphH)
        if (theme.useBentoTile || theme.useGlassRim) {
            drawStyledTile(c, graphRect, 32f, theme)
        }
        val graphInner = RectF(
            graphRect.left + tilePadX,
            graphRect.top + tilePadY,
            graphRect.right - tilePadX,
            graphRect.bottom - tilePadY,
        )
        val glowColor = if (theme.isDark) Color.WHITE else theme.accent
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
                monthLabelPaint = text(if (isWide) 20f else 22f, theme.textSecondary),
                monthLabelHeightPx = monthH,
                cellGlow = cellGlowLambda(config, p),
                cellGlowColor = glowColor,
            ),
        )
        cursorY = graphRect.bottom + (if (isWide) 16f else 24f)

        // Peak-day callout
        if (config.showPeakCallout && stats.bestDay != null) {
            val shortDate = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
            val peakText = "Peak day · ${stats.bestDay.date.format(shortDate)} · ${numbers.format(stats.bestDay.count)} contributions"
            val dotR = 7f
            c.drawCircle(pad + dotR, cursorY + 14f, dotR, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = theme.accent })
            c.drawText(peakText, pad + dotR * 2 + 14f, cursorY + 22f, text(if (isWide) 22f else 24f, theme.textSecondary, mono = true))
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
            val colW = (w - 2 * pad) / 3f
            val divPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = theme.tileBorder
                strokeWidth = 2f
            }
            val valP = numberPaint(if (isWide) 46f else 62f, theme.textPrimary, bold(700))
            val capP = text(if (isWide) 20f else 26f, theme.textSecondary)
            stripItems.forEachIndexed { idx, (value, caption) ->
                val x = pad + idx * colW + (if (idx > 0) 24f else 0f)
                if (idx > 0) {
                    val dx = pad + idx * colW
                    c.drawLine(dx, stripTop + 10f, dx, stripTop + stripH - 10f, divPaint)
                }
                c.drawText(value, x, stripTop + valP.textSize * 0.95f, valP)
                c.drawText(caption, x, stripTop + valP.textSize + (if (isWide) 28f else 36f), capP)
            }
        }

        // 6. Minimal branding footer
        if (config.showBranding) {
            val footP = text(if (isWide) 22f else 24f, theme.textSecondary, mono = true)
            c.drawText("GH Widgets", pad, footY, footP)
            val handle = "github.com/$login"
            c.drawText(handle, w - pad - footP.measureText(handle), footY, footP)
        }

        // 7. Nothing OS corner red pulse when animating
        if (config.twinkleSpeed != TwinkleSpeed.OFF && p < 0.999f && config.template == ShareTemplate.NOTHING_OS) {
            val cycles = config.twinkleSpeed.cycles
            val redPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            var dotIdx = 0
            for (row in 0..2) {
                for (col in 0..(2 - row)) {
                    val pulse = (0.5 + 0.5 * kotlin.math.sin(p * Math.PI * 2.0 * cycles - dotIdx * 0.65)).toFloat()
                    redPaint.color = ColorUtils.setAlphaComponent(0xFFD71921.toInt(), (70 + pulse * 185).toInt())
                    c.drawCircle(w - 64f - col * 18f, 64f + row * 18f, 4f + pulse * 2.2f, redPaint)
                    dotIdx++
                }
            }
        }

        c.restoreToCount(save)
    }

    private fun drawOrbit(c: Canvas, x: Float, y: Float, r: Float, theme: PosterTheme, phase: Double) {
        val brush = Paint(Paint.ANTI_ALIAS_FLAG)
        c.save()
        c.translate(x, y)
        c.rotate(-23f)
        brush.style = Paint.Style.STROKE
        fun rings(front: Boolean) {
            repeat(5) { i ->
                val a = r * (.75f + i * .062f)
                brush.strokeWidth = r * (if (i == 1) .046f else .012f)
                brush.color = ColorUtils.blendARGB(theme.accent, theme.textPrimary, i * .17f)
                c.drawArc(-a, -a * .24f, a, a * .24f, if (front) 0f else 180f, 180f, false, brush)
            }
        }
        rings(false)
        brush.style = Paint.Style.FILL
        brush.shader = RadialGradient(-r * .28f, -r * .37f, r,
            intArrayOf(theme.textPrimary, theme.accent, theme.bgBottom), floatArrayOf(0f, .43f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(0f, 0f, r * .62f, brush)
        brush.shader = null
        brush.style = Paint.Style.STROKE
        rings(true)
        brush.style = Paint.Style.FILL
        brush.color = theme.textPrimary
        c.drawCircle(r * .84f * kotlin.math.cos(phase).toFloat(), r * .202f * kotlin.math.sin(phase).toFloat(), .052f * r, brush)
        c.restore()
    }

    private fun drawAlpine(c: Canvas, w: Float, bottom: Float, theme: PosterTheme, phase: Double) {
        val brush = Paint(Paint.ANTI_ALIAS_FLAG)
        val path = android.graphics.Path()
        brush.color = theme.accent
        c.drawCircle(w * .855f, bottom * .69f, bottom * .095f, brush)
        for (layer in 0..3) {
            path.rewind()
            path.moveTo(0f, bottom)
            for (i in 0..100) {
                val t = i / 100f
                val drift = .025 * kotlin.math.sin(phase) * (layer + 1)
                val ridge = kotlin.math.abs(t - .5f) * .36 +
                    .045 * kotlin.math.sin(t * 17 + layer * 4 + drift) +
                    .015 * kotlin.math.sin(t * 49 + layer + drift) +
                    .006 * kotlin.math.cos(t * 135 + layer)
                path.lineTo(w * t, bottom * (.82f + layer * .058f - ridge.toFloat()))
            }
            path.lineTo(w, bottom)
            path.close()
            brush.color = ColorUtils.blendARGB(theme.accent, theme.bgTop, .25f + layer * .20f)
            c.drawPath(path, brush)
        }
    }

    private fun drawSpeedway(c: Canvas, x: Float, y: Float, r: Float, theme: PosterTheme, phase: Double) {
        val brush = Paint(Paint.ANTI_ALIAS_FLAG)
        c.save()
        c.translate(x, y)
        c.skew(-.32f, 0f)
        val unit = r * .18f
        for (row in -4..3) {
            for (col in -4..3) {
                if ((row + col) % 2 != 0) continue
                val wave = (.5 + .5 * kotlin.math.sin(phase + col * .7 + row * .35)).toFloat()
                brush.color = ColorUtils.blendARGB(theme.accent, theme.textPrimary, wave)
                c.drawRect(col * unit, row * unit, (col + 1) * unit, (row + 1) * unit, brush)
            }
        }
        brush.color = theme.accent
        repeat(3) { i ->
            val left = (-5f - i * .7f) * unit
            c.drawRect(left, -4 * unit, left + unit * .4f, 4 * unit, brush)
        }
        c.restore()
    }


    private fun drawPoster(
        c: Canvas, data: UserData, avatar: Bitmap?, design: WidgetDesign, config: ShareConfig,
        theme: PosterTheme, stats: Stats, numbers: NumberFormat, bold: (Int) -> Typeface, p: Float,
    ) {
        val w = config.format.width.toFloat()
        val h = config.format.height.toFloat()
        val wide = config.format == ShareFormat.WIDE
        val story = config.format == ShareFormat.STORY
        val print = config.template == ShareTemplate.LETTERPRESS
        val alpine = config.template == ShareTemplate.ALPINE
        val speedway = config.template == ShareTemplate.SPEEDWAY
        val vinyl = config.template == ShareTemplate.VINYL
        val pad = if (wide) 64f else 68f
        val ink = theme.textPrimary
        val muted = theme.textSecondary
        val accent = theme.accent
        val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        c.drawRect(0f, 0f, w, h, Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h, theme.bgTop, theme.bgBottom, Shader.TileMode.CLAMP)
        })
        val topY = if (story) 110f else if (wide) 36f else 48f
        val center = if (story) 490f else if (wide) 245f else h * .302f
        val radius = if (wide) 134f else minOf(h * .167f, w * .202f)
        val cx = w - pad - radius
        val phase = p * Math.PI * 2
        if (alpine) {
            drawAlpine(c, w, if (story) 772f else h * (if (wide) .42f else .46f), theme, phase)
        } else if (speedway) {
            drawSpeedway(c, pad + radius * 1.21f, center, radius * .88f, theme, phase)
        } else if (config.template == ShareTemplate.ORBIT) {
            drawOrbit(c, cx, center, radius, theme, phase)
        } else if (vinyl) {
            brush.shader = android.graphics.SweepGradient(cx, center,
                intArrayOf(ink, accent, ink, accent, ink), null)
            c.save()
            c.rotate(180f * p, cx, center)
            c.drawCircle(cx, center, radius, brush)
            brush.shader = null
            brush.color = theme.bgTop
            for (i in 14..39) c.drawCircle(cx, center, radius * i / 40, brush.apply {
                style = Paint.Style.STROKE
                strokeWidth = radius / 65
            })
            brush.style = Paint.Style.FILL
            brush.color = accent
            c.drawCircle(cx, center, radius * .34f, brush)
            brush.color = theme.bgTop
            c.drawCircle(cx, center, radius * .055f, brush)
            c.restore()
        } else if (print) {
            c.save()
            c.rotate(12f * p, cx, center)
            repeat(30) {
                c.drawRect(cx - radius * .035f, center - radius, cx + radius * .035f, center, brush)
                c.rotate(12f, cx, center)
            }
            c.restore()
            c.drawCircle(cx, center, radius * .46f, brush)
        } else {
            // Each bar represents up to seven days, with square-root scaling for outliers.
            val weeks = data.contributions.days.takeLast(371).chunked(7).map { week -> week.sumOf { it.count } }
            val peak = (weeks.maxOrNull() ?: 0).coerceAtLeast(1)
            val step = radius * 2 / weeks.size.coerceAtLeast(1)
            brush.strokeCap = Paint.Cap.ROUND
            brush.strokeWidth = step * .62f
            weeks.forEachIndexed { i, count ->
                val x = cx - radius + step * (i + .5f)
                val length = radius * kotlin.math.sqrt(count.toFloat() / peak)
                brush.color = ColorUtils.blendARGB(accent, ink, (.25 + .25 * kotlin.math.sin(phase + i * .21)).toFloat())
                c.drawLine(x, center - length, x, center + length + 1f, brush)
            }
        }

        val caption = text(if (story) 30f else if (wide) 22f else 26f, muted, mono = true)
        val login = data.profile?.login ?: data.contributions.username
        val title = "GITHUB  /  LAST 12 MONTHS"
        val titleX = w - pad - caption.measureText(title)
        if (config.showProfile) {
            val avSize = if (story) 88f else if (wide) 60f else 76f
            drawAvatar(c, avatar, data.profile?.displayName ?: login, pad, topY, avSize, accent, ink)
            val loginX = pad + avSize + 20f
            c.drawText(ellipsize("@$login", caption, titleX - loginX - 32f), loginX, topY + avSize * .62f, caption)
        }
        c.drawText(title, titleX, topY + (if (story) 55f else if (wide) 38f else 47f), caption)
        val (value, label) = when (config.headline) {
            ShareHeadline.TOTAL -> numbers.format(stats.total) to if (stats.total == 1) "contribution" else "contributions"
            ShareHeadline.STREAK -> numbers.format(stats.longestStreak) to "longest streak (days)"
            ShareHeadline.ACTIVE_DAYS -> numbers.format(stats.activeDays) to "active days"
        }
        val available = if (alpine) w * .46f else cx - radius - pad - 48f
        val face = if (print && config.numberFont == null) Typeface.create("serif", Typeface.BOLD) else bold(800)
        val hero = numberPaint(if (wide) 198f else minOf(h * .19f, 242f), ink, face).apply {
            letterSpacing = -.04f
            textSize *= minOf(1f, available / measureText(value))
        }
        val anchor = when {
            alpine -> w / 2f
            speedway -> w - pad
            else -> pad
        }
        hero.textAlign = when {
            alpine -> Paint.Align.CENTER
            speedway -> Paint.Align.RIGHT
            else -> Paint.Align.LEFT
        }
        if (speedway) hero.textSkewX = -.12f
        val sub = text(if (wide) 48f else 40f, ink, bold = true).apply { textAlign = hero.textAlign }
        if (alpine) {
            hero.textSize = minOf(hero.textSize, h * .138f)
            c.drawText(label, anchor, h * .168f, sub)
            c.drawText(value, anchor, (if (story) 505f else h * .292f), hero)
        } else {
            val baseline = center + hero.textSize * .14f
            if (wide) {
                val gap = 40f
                hero.textSize *= minOf(1f, (available - gap - sub.measureText(label)) / hero.measureText(value))
                val numberY = center - (hero.ascent() + hero.descent()) / 2f
                val labelX = if (speedway) anchor else anchor + hero.measureText(value) + gap
                val valueX = if (speedway) anchor - sub.measureText(label) - gap else anchor
                c.drawText(value, valueX, numberY, hero)
                c.drawText(label, labelX, numberY - 6f, sub)
            } else {
                c.drawText(value, anchor, baseline, hero)
                c.drawText(label, anchor, baseline + hero.textSize * .18f + 48f, sub)
            }
        }

        // Size the grid to its actual cells so its edges line up with the header and stats.
        val days = data.contributions.days
        val graphTop = when {
            story -> 816f
            wide -> 398f
            else -> h * .50f
        }
        val labelHeight = if (story) 50f else if (wide) 32f else 40f
        val spec = GraphPainter.Spec(
            levels = theme.levels, radiusFraction = theme.cellRadiusFraction,
            weekStartsMonday = design.weekStartsMonday, weeks = 53, maxCellPx = 42f,
            monthLabelPaint = text(if (story) 30f else if (wide) 22f else 24f, muted),
            monthLabelHeightPx = labelHeight,
            cellGlow = cellGlowLambda(config, p),
            cellGlowColor = if (theme.isDark) Color.WHITE else theme.accent,
        )
        fun grid(top: Float, weeks: Int, entries: List<com.example.githubwidget.data.Day>): Float {
            val cell = (w - 2 * pad) / (weeks + (weeks - 1) * GraphPainter.GAP)
            val bottom = top + labelHeight + cell * (7 + 6 * GraphPainter.GAP)
            GraphPainter.draw(c, RectF(pad, top, w - pad, bottom), entries, spec.copy(weeks = weeks))
            return bottom
        }
        val graphBottom = if (story) {
            // Wrap at a week boundary, keeping the newest 26 weeks on the second line.
            val latest = days.lastOrNull()?.date ?: java.time.LocalDate.now()
            val split = GraphPainter.weekStart(latest, design.weekStartsMonday).minusWeeks(25)
            val earlier = days.takeWhile { it.date < split }
            val end = split.minusDays(1)
            val first = if (earlier.lastOrNull()?.date == end) earlier
                else earlier + com.example.githubwidget.data.Day(end, 0, 0)
            val middle = grid(graphTop, 27, first)
            grid(middle + 38f, 26, days.drop(earlier.size))
        } else {
            grid(graphTop, 53, days)
        }
        val footY = h - (if (story) 88f else if (wide) 32f else 48f)
        val statSize = when {
            story -> 86f
            wide -> 54f
            else -> h * .066f
        }
        val statsBase = footY - (if (story) 116f else if (wide) 62f else h * .092f)
        val ruleY = statsBase - statSize * 1.27f - (if (story) 64f else if (wide) 40f else 56f)
        val peakY = graphBottom + (ruleY - graphBottom) * .55f + caption.textSize * .3f
        if (config.showPeakCallout) stats.bestDay?.let { day ->
            val date = day.date.format(DateTimeFormatter.ofPattern("MMM d"))
            val peak = text(if (story) 34f else if (wide) 24f else 30f, ink, mono = true)
            c.drawText("Peak day  /  $date", pad, peakY, peak)
            peak.textAlign = Paint.Align.RIGHT
            val unit = if (day.count == 1) "contribution" else "contributions"
            c.drawText("${numbers.format(day.count)} $unit", w - pad, peakY, peak)
        }
        if (config.showStatsStrip) {
            val rule = Paint().apply { color = ColorUtils.setAlphaComponent(muted, 110); strokeWidth = 2f }
            c.drawLine(pad, ruleY, w - pad, ruleY, rule)
            val metrics = listOf("Contributions" to stats.total, "Active days" to stats.activeDays, "Best streak (days)" to stats.longestStreak)
            val labelPaint = text(if (story) 32f else if (wide) 24f else 28f, muted)
            val statPaint = numberPaint(statSize, ink, bold(700))
            val maxWidth = (w - 2 * pad) / 3 - 16f
            val widest = metrics.maxOf { statPaint.measureText(numbers.format(it.second)) }
            statPaint.textSize *= minOf(1f, maxWidth / widest)
            metrics.forEachIndexed { i, (key, count) ->
                val align = when (i) {
                    0 -> Paint.Align.LEFT
                    1 -> Paint.Align.CENTER
                    else -> Paint.Align.RIGHT
                }
                val x = pad + i * (w - pad * 2) / 2
                labelPaint.textAlign = align
                statPaint.textAlign = align
                c.drawText(key, x, statsBase - statSize * 1.04f, labelPaint)
                c.drawText(numbers.format(count), x, statsBase, statPaint)
            }
        }

        if (config.showArchetype) c.drawText(archetype(stats).badge, pad, footY, text(if (story) 30f else if (wide) 22f else 26f, accent, bold = true, mono = true))
        if (config.showBranding) c.drawText("GH Widgets", w - pad - caption.measureText("GH Widgets"), footY, caption)
    }


    private fun drawStoryRibbon(
        c: Canvas,
        w: Int,
        h: Int,
        data: UserData,
        avatar: Bitmap?,
        stats: Stats,
        numbers: NumberFormat,
        bold: (Int) -> Typeface,
        theme: PosterTheme,
        config: ShareConfig,
        p: Float,
    ) {
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h.toFloat(), theme.bgTop, theme.bgBottom, Shader.TileMode.CLAMP)
        })
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                w * 0.84f, h * 0.55f, h * 0.52f,
                ColorUtils.setAlphaComponent(theme.accent, 52), 0x00000000, Shader.TileMode.CLAMP,
            )
        })
        val pad = 64f
        val leftW = w * 0.56f
        val ribbonLeft = w * 0.62f
        val ribbonRight = w - pad
        val ribbonTop = h * 0.08f
        val ribbonBottom = h * 0.90f

        // Right-side vertical glowing heatmap ribbon (7 columns x ~34 rows)
        val days = data.contributions.days.takeLast(7 * 34)
        val cols = 7
        val rows = (days.size / cols).coerceAtLeast(1)
        val gap = 7f
        val cellW = (ribbonRight - ribbonLeft - gap * (cols - 1)) / cols
        val cellH = (ribbonBottom - ribbonTop - gap * (rows - 1)) / rows
        val cellSize = minOf(cellW, cellH)
        val gridW = cellSize * cols + gap * (cols - 1)
        val gridH = cellSize * rows + gap * (rows - 1)
        val startX = ribbonLeft + (ribbonRight - ribbonLeft - gridW) / 2f
        val startY = ribbonTop + (ribbonBottom - ribbonTop - gridH) / 2f
        val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = cellSize * theme.cellRadiusFraction
        val cycles = config.twinkleSpeed.cycles
        val glowColor = if (theme.isDark) Color.WHITE else theme.accent
        days.forEachIndexed { idx, day ->
            val col = idx % cols
            val row = idx / cols
            val x = startX + col * (cellSize + gap)
            val y = startY + row * (cellSize + gap)
            val lv = day.level.coerceIn(0, 4)
            var color = theme.levels[lv]
            val glow = if (cycles > 0f && p < 0.999f) {
                computeCellGlow(config.dotAnimation, row, col, rows, cols, lv, p, cycles)
            } else 0f
            if (glow > 0.01f) {
                color = ColorUtils.blendARGB(color, glowColor, glow * 0.55f)
            }
            cellPaint.color = color
            val scale = 1f + 0.10f * glow
            val inset = cellSize * (1f - scale) / 2f
            c.drawRoundRect(x + inset, y + inset, x + cellSize - inset, y + cellSize - inset, r * scale, r * scale, cellPaint)
            if (stats.bestDay?.date == day.date) {
                c.drawRoundRect(x - 3f, y - 3f, x + cellSize + 3f, y + cellSize + 3f, r + 2f, r + 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 4f
                    color = Color.WHITE
                })
            }
        }

        // Left column: identity, hero, archetype, evenly spaced stacked stats
        var y = startY
        val login = data.profile?.login ?: data.contributions.username
        val name = data.profile?.displayName ?: login
        if (config.showProfile) {
            drawAvatar(c, avatar, name, pad, y, 76f, theme.accent, theme.textPrimary)
            val nameP = text(30f, theme.textPrimary, bold = true)
            val loginP = text(22f, theme.textSecondary)
            c.drawText(ellipsize(name, nameP, leftW - 104f), pad + 92f, y + 34f, nameP)
            c.drawText(ellipsize("@$login", loginP, leftW - 104f), pad + 92f, y + 66f, loginP)
            y += 126f
        }
        val eyebrowP = text(22f, theme.accent, bold = true, mono = true).apply { letterSpacing = 0.12f }
        c.drawText("${Year.now().value} IN COMMITS", pad, y, eyebrowP)
        y += 134f

        val (heroNum, heroLabel) = when (config.headline) {
            ShareHeadline.TOTAL -> numbers.format(stats.total) to "contributions"
            ShareHeadline.STREAK -> "${numbers.format(stats.longestStreak)}d" to "longest streak"
            ShareHeadline.ACTIVE_DAYS -> numbers.format(stats.activeDays) to "active days"
        }
        val heroP = numberPaint(124f, theme.textPrimary, bold(800)).apply { letterSpacing = -0.03f }
        c.drawText(heroNum, pad - 4f, y, heroP)
        y += 48f
        c.drawText(heroLabel, pad, y, text(34f, theme.textSecondary))
        y += 46f

        if (config.showArchetype) {
            val arch = archetype(stats)
            val bp = text(20f, theme.accent, bold = true, mono = true).apply { letterSpacing = 0.08f }
            val bw = bp.measureText(arch.badge) + 36f
            val pill = RectF(pad, y, pad + bw, y + 44f)
            c.drawRoundRect(pill, 22f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ColorUtils.setAlphaComponent(theme.accent, 28) })
            c.drawRoundRect(pill, 22f, 22f, Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = ColorUtils.setAlphaComponent(theme.accent, 160) })
            c.drawText(arch.badge, pill.left + 18f, pill.centerY() + 7f, bp)
            y += 74f
            c.drawText(ellipsize(arch.subtitle, text(22f, theme.textSecondary), leftW - pad), pad, y, text(22f, theme.textSecondary))
            y += 56f
        }

        if (config.showStatsStrip) {
            val peakMonth = stats.months.maxByOrNull { it.second }?.first?.month
                ?.getDisplayName(TextStyle.SHORT, Locale.getDefault()) ?: "—"
            val busiestDay = stats.busiestWeekday?.getDisplayName(TextStyle.SHORT, Locale.getDefault()) ?: "—"
            val shortDate = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())
            val rowsList = buildList {
                add("${numbers.format(stats.longestStreak)}d" to "Longest streak")
                add(peakMonth to "Peak month")
                add(busiestDay to "Most active")
                if (config.showPeakCallout && stats.bestDay != null) {
                    add("${stats.bestDay.date.format(shortDate)} · ${stats.bestDay.count}" to "Peak day")
                }
            }
            val valP = numberPaint(46f, theme.textPrimary, bold(700))
            val capP = text(22f, theme.textSecondary)
            val divP = Paint().apply { color = theme.tileBorder; strokeWidth = 1.5f }
            val bottomLimit = startY + gridH - 40f
            val stepY = ((bottomLimit - y) / rowsList.size.coerceAtLeast(1)).coerceIn(96f, 160f)
            rowsList.forEachIndexed { idx, (v, cap) ->
                val rowY = y + idx * stepY
                c.drawText(v, pad, rowY, valP)
                c.drawText(cap, pad, rowY + 32f, capP)
                if (idx < rowsList.lastIndex) {
                    c.drawLine(pad, rowY + 56f, leftW, rowY + 56f, divP)
                }
            }
        }
        if (config.showBranding) {
            c.drawText("GH Widgets · github.com/$login", pad, h - 72f, text(20f, theme.textSecondary, mono = true))
        }
    }

    private fun cellGlowLambda(
        config: ShareConfig,
        p: Float,
    ): ((col: Int, row: Int, weeks: Int, level: Int) -> Float)? {
        val cycles = config.twinkleSpeed.cycles
        if (cycles <= 0f || p >= 0.999f) return null
        val anim = config.dotAnimation
        return { col, row, weeks, level ->
            computeCellGlow(anim, col, row, weeks, 7, level, p, cycles)
        }
    }

    private fun computeCellGlow(
        animation: DotAnimation,
        col: Int,
        row: Int,
        cols: Int,
        rows: Int,
        level: Int,
        p: Float,
        cycles: Float,
    ): Float {
        if (level <= 0) return 0f
        val theta = p * Math.PI * 2.0 * cycles
        val levelBoost = 0.55f + 0.45f * (level / 4f)
        return when (animation) {
            DotAnimation.TWINKLE -> {
                val seed = (col * 17 + row * 31) * 2.3999632
                val s = (0.5 + 0.5 * kotlin.math.sin(theta + seed)).toFloat()
                (s * s) * levelBoost * 0.85f
            }
            DotAnimation.WAVE -> {
                val normX = col.toDouble() / cols.coerceAtLeast(1)
                val normY = row.toDouble() / rows.coerceAtLeast(1)
                val s = (0.5 + 0.5 * kotlin.math.sin(theta - normX * Math.PI * 2.0 - normY * 0.9)).toFloat()
                (s * s * s) * levelBoost
            }
            DotAnimation.PULSE -> {
                val dx = (col.toDouble() / cols.coerceAtLeast(1) - 0.5) * 2.0
                val dy = (row.toDouble() / rows.coerceAtLeast(1) - 0.5) * 2.0
                val dist = kotlin.math.sqrt(dx * dx + dy * dy)
                val s = (0.5 + 0.5 * kotlin.math.sin(theta - dist * Math.PI * 1.8)).toFloat()
                (s * s) * levelBoost
            }
            DotAnimation.CASCADE -> {
                val normY = row.toDouble() / rows.coerceAtLeast(1)
                val s = (0.5 + 0.5 * kotlin.math.sin(theta - normY * Math.PI * 2.0 - col * 0.22)).toFloat()
                (s * s * s) * levelBoost
            }
            DotAnimation.SPARKLE -> {
                val seed = (col * 29 + row * 53) * 1.6180339 * Math.PI * 2.0
                val s = (0.5 + 0.5 * kotlin.math.sin(theta + seed)).toFloat()
                val sharp = s * s * s * s * s * s
                (sharp * (0.65f + 0.35f * (level / 4f))).coerceIn(0f, 1f)
            }
        }
    }

    private fun resolveTheme(
        context: Context,
        design: WidgetDesign,
        template: ShareTemplate,
        cellShapeOverride: CellShape?,
        bgPreset: ShareBgPreset = ShareBgPreset.AUTO,
        dotPaletteId: String? = null,
    ): PosterTheme {
        val isLight = if (bgPreset != ShareBgPreset.AUTO) bgPreset.light else (template == ShareTemplate.CLEAN_LIGHT || template == ShareTemplate.LETTERPRESS)
        val effectiveDesign = design.copy(
            paletteId = dotPaletteId ?: design.paletteId,
            background = if (isLight) Background.LIGHT else Background.DARK,
            opacity = 100,
        )
        val palette = Palettes.colors(context, effectiveDesign, dark = !isLight)
        val cellR = cellShapeOverride?.radiusFraction
        val base = when (template) {
            ShareTemplate.ALPINE, ShareTemplate.ORBIT, ShareTemplate.SPEEDWAY,
            ShareTemplate.VINYL, ShareTemplate.LETTERPRESS, ShareTemplate.PULSE -> {
                val paper = template == ShareTemplate.LETTERPRESS
                val bg = when (template) {
                    ShareTemplate.ALPINE -> 0xFF201631.toInt()
                    ShareTemplate.ORBIT -> 0xFF0B0D26.toInt()
                    ShareTemplate.SPEEDWAY -> 0xFF102EAA.toInt()
                    ShareTemplate.VINYL -> 0xFF2B0C20.toInt()
                    ShareTemplate.PULSE -> 0xFF081811.toInt()
                    else -> 0xFFFFF0D6.toInt()
                }
                val ink = if (paper) 0xFF291C15.toInt() else 0xFFFFF6EB.toInt()
                val muted = if (paper) 0xFF694F3B.toInt() else 0xFFC9C5BB.toInt()
                val accent = when {
                    dotPaletteId != null -> palette.accent
                    isLight -> 0xFFBF3515.toInt()
                    template == ShareTemplate.ALPINE -> 0xFFFF996B.toInt()
                    template == ShareTemplate.ORBIT -> 0xFFAC90FF.toInt()
                    template == ShareTemplate.SPEEDWAY -> 0xFFFFDA36.toInt()
                    template == ShareTemplate.PULSE -> 0xFFBEFF47.toInt()
                    paper -> 0xFFFF865D.toInt()
                    else -> 0xFFFF659A.toInt()
                }
                val stops = floatArrayOf(.12f, .38f, .58f, .78f, 1f)
                val levels = if (dotPaletteId != null) palette.levels else IntArray(stops.size) { i ->
                    ColorUtils.blendARGB(bgPreset.top ?: bg, accent, stops[i])
                }
                PosterTheme(bg, bg, bg, muted, ink, muted, accent, levels, !isLight,
                    cellR ?: if (template == ShareTemplate.VINYL) .5f else .08f)
            }
            ShareTemplate.STORY_RIBBON, ShareTemplate.EDITORIAL_DARK -> PosterTheme(
                bgTop = 0xFF0B0D14.toInt(),
                bgBottom = 0xFF121622.toInt(),
                tileBg = 0xFF161B28.toInt(),
                tileBorder = 0xFF272E42.toInt(),
                textPrimary = 0xFFF6F7FB.toInt(),
                textSecondary = 0xFF9AA3B8.toInt(),
                accent = palette.accent,
                levels = palette.levels,
                isDark = true,
                cellRadiusFraction = cellR ?: design.cellShape.radiusFraction,
            )
            ShareTemplate.NOTHING_OS -> PosterTheme(
                bgTop = 0xFF0E0E0E.toInt(),
                bgBottom = 0xFF141414.toInt(),
                tileBg = 0xFF1A1A1A.toInt(),
                tileBorder = 0xFF2E2E2E.toInt(),
                textPrimary = 0xFFF5F5F5.toInt(),
                textSecondary = 0xFFA0A0A0.toInt(),
                accent = if (dotPaletteId != null) palette.accent else 0xFFD71921.toInt(),
                levels = if (dotPaletteId != null) palette.levels else intArrayOf(0xFF242424.toInt(), 0xFF5A5A5A.toInt(), 0xFF8C8C8C.toInt(), 0xFFC0C0C0.toInt(), 0xFFF5F5F5.toInt()),
                isDark = true,
                cellRadiusFraction = cellR ?: 0.5f,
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
                accent = if (dotPaletteId != null) palette.accent else 0xFF2ECC71.toInt(),
                levels = if (dotPaletteId != null) palette.levels else intArrayOf(0xFF151C18.toInt(), 0xFF123923.toInt(), 0xFF17613A.toInt(), 0xFF209351.toInt(), 0xFF2ECC71.toInt()),
                isDark = true,
                cellRadiusFraction = cellR ?: 0.22f,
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
                cellRadiusFraction = cellR ?: 0.32f,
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
                cellRadiusFraction = cellR ?: 0.34f,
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
                cellRadiusFraction = cellR ?: design.cellShape.radiusFraction,
                useBentoTile = true,
            )
        }
        return if (bgPreset.top != null && bgPreset.bottom != null) {
            base.copy(
                bgTop = bgPreset.top,
                bgBottom = bgPreset.bottom,
                isDark = !bgPreset.light,
                textPrimary = if (bgPreset.light) 0xFF141A24.toInt() else 0xFFF6F7FB.toInt(),
                textSecondary = if (bgPreset.light) 0xFF566275.toInt() else 0xFF9AA3B8.toInt(),
                tileBorder = if (bgPreset.light) 0xFFD9DFE8.toInt() else 0x33FFFFFF,
            )
        } else {
            base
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
