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
import android.icu.text.BreakIterator
import androidx.core.content.FileProvider
import androidx.core.graphics.ColorUtils
import com.example.githubwidget.data.Day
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
import java.io.IOException
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.Year
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

enum class ShareTemplate(val label: String, val artwork: Boolean = false) {
    SKYLINE("Skyline", true),
    OVERPRINT("Overprint", true),
    PLANET("Orbit", true),
    WAVEFORM("Pulse", true),
    ALPINE("Alpine"),
    ORBIT("Orbit Classic"),
    SPEEDWAY("Speedway"),
    VINYL("Vinyl"),
    LETTERPRESS("Letterpress"),
    PULSE("Pulse Classic"),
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
    val template: ShareTemplate = ShareTemplate.SKYLINE,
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
                template = ShareTemplate.entries.firstOrNull { it.name == p.getString("template", null) } ?: ShareTemplate.SKYLINE,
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

    internal fun contributionCsv(days: List<Day>): String = buildString {
        append("date,count\r\n")
        for (day in days.distinctBy { it.date }.sortedBy { it.date }) {
            append(day.date).append(',').append(day.count).append("\r\n")
        }
    }

    suspend fun shareCsv(context: Context, days: List<Day>): Boolean {
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "shared").apply { mkdirs() }
            var export: File? = null
            try {
                val target = File.createTempFile("github-contributions-", ".csv", dir)
                export = target
                target.writeText(contributionCsv(days))
                target
            } catch (_: IOException) {
                export?.delete()
                null
            }
        } ?: return false

        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(null, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(send, "Share contribution data")
            if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
            true
        } catch (_: RuntimeException) {
            withContext(Dispatchers.IO) { file.delete() }
            false
        }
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

        if (config.template.artwork) {
            drawStudioPoster(c, data, avatar, config, theme, stats, numbers, bold, p)
            c.restoreToCount(save)
            return
        }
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

        val wide = config.format == ShareFormat.WIDE
        val story = config.format == ShareFormat.STORY
        val square = config.format == ShareFormat.SQUARE
        val pad = if (wide) 64f else 68f
        val top = if (story) 100f else if (wide) 38f else 56f
        val bottom = h - if (story) 96f else if (wide) 36f else 52f
        val right = w - pad
        val width = right - pad
        val login = data.profile?.login ?: data.contributions.username
        val name = data.profile?.displayName ?: login
        val ink = theme.textPrimary
        val muted = theme.textSecondary
        val small = if (story) 30f else if (wide) 23f else 26f
        val eyebrow = "${Year.now().value} IN COMMITS"
        val mono = text(small, muted, mono = true).apply { letterSpacing = .08f }
        val eyebrowX = if (!config.showProfile) pad else
            right - mono.measureText(eyebrow) - (if (theme.dotCornerMotif) 76f else 0f)
        val headerH = if (!config.showProfile) small else if (wide) 72f else if (story) 104f else 88f
        if (config.showProfile) {
            drawAvatar(c, avatar, name, pad, top, headerH, theme.accent, ink)
            val x = pad + headerH + 24f
            val nameP = text(small * 1.42f, ink, bold = true)
            val loginP = text(small, muted)
            val room = eyebrowX - x - 28f
            c.drawText(ellipsize(name, nameP, room), x, top + headerH * .42f, nameP)
            c.drawText(ellipsize("@$login", loginP, room), x, top + headerH * .86f, loginP)
        }
        c.drawText(eyebrow, eyebrowX, top + headerH / 2 - (mono.ascent() + mono.descent()) / 2, mono)

        val footerH = if (config.showBranding) small * 3 else 0f
        val statsH = if (config.showStatsStrip) small * 5.4f else 0f
        val stripTop = bottom - footerH - statsH
        val peak = stats.bestDay?.takeIf { config.showPeakCallout }
        val tile = theme.useBentoTile || theme.useGlassRim
        val inset = if (tile) (if (wide) 18f else 26f) else 0f
        val grid = YearGrid(width - inset * 2, story, wide)
        val graphH = grid.height + inset * 2
        val peakH = if (peak != null) small * 2.6f else 0f
        val headerBottom = top + headerH
        val space = stripTop - headerBottom - graphH - peakH
        val graphTop = headerBottom + space * (if (config.showStatsStrip) .83f else .71f)
        val graph = RectF(pad, graphTop, right, graphTop + graphH)
        if (tile) drawStyledTile(c, graph, 32f, theme)
        grid.draw(c, pad + inset, graphTop + inset, data, design, config, theme, p)

        val (value, label) = headline(config, stats, numbers)
        val badgeH = if (config.showArchetype) small * 1.95f else 0f
        val heroArea = graphTop - headerBottom
        val badgeGap = if (config.showArchetype) heroArea * .095f else 0f
        val heroH = heroArea - badgeH - badgeGap
        val labelP = text(small * 1.55f, muted)
        val inline = wide || square
        val heroW = if (inline) width - labelP.measureText(label) - 32f else width
        val heroP = numberPaint(minOf(heroH * (if (inline) .73f else .56f), 288f), ink, bold(800)).apply {
            letterSpacing = -.03f
            textSize *= minOf(1f, heroW / measureText(value))
        }
        val labelH = if (inline) 0f else labelP.textSize * 1.6f
        val baseline = headerBottom + (heroH - labelH - heroP.ascent() - heroP.descent()) / 2
        c.drawText(value, pad, baseline, heroP)
        if (inline) {
            c.drawText(label, pad + heroP.measureText(value) + 28f, baseline - 4f, labelP)
        } else {
            c.drawText(label, pad, baseline + heroP.descent() + labelP.textSize, labelP)
        }
        if (config.showArchetype) {
            val arch = archetype(stats)
            val badgeP = text(small * .86f, theme.accent, bold = true, mono = true)
            val noteP = text(small, muted)
            val y = graphTop - badgeGap - badgeH / 2
            val pill = RectF(pad, y - badgeH / 2, pad + badgeP.measureText(arch.badge) + 44f, y + badgeH / 2)
            c.drawRoundRect(pill, badgeH / 2, badgeH / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ColorUtils.setAlphaComponent(theme.accent, 28)
            })
            c.drawText(arch.badge, pad + 22f, y - (badgeP.ascent() + badgeP.descent()) / 2, badgeP)
            val x = pill.right + 22f
            c.drawText(ellipsize(arch.subtitle, noteP, right - x), x, y - (noteP.ascent() + noteP.descent()) / 2, noteP)
        }

        if (peak != null) {
            val date = peak.date.format(DateTimeFormatter.ofPattern("MMM d"))
            val y = graph.bottom + peakH * .74f
            val count = numbers.format(peak.count) + if (peak.count == 1) " contribution" else " contributions"
            val peakP = text(small, ink, mono = true)
            c.drawText("Peak day  /  $date", pad, y, peakP)
            c.drawText(count, right - peakP.measureText(count), y, peakP)
        }
        if (config.showStatsStrip) {
            val rule = Paint().apply { color = ColorUtils.setAlphaComponent(muted, 96); strokeWidth = 2f }
            c.drawLine(pad, stripTop, right, stripTop, rule)
            val valP = numberPaint(small * 2.25f, ink, bold(700))
            val capP = text(small, muted)
            summaryMetrics(stats, numbers).forEachIndexed { i, (caption, metric) ->
                val align = when (i) {
                    0 -> Paint.Align.LEFT
                    1 -> Paint.Align.CENTER
                    else -> Paint.Align.RIGHT
                }
                val x = pad + width * i / 2
                valP.textAlign = align
                capP.textAlign = align
                valP.textSize = small * 2.25f
                valP.textSize *= minOf(1f, (width / 3 - 20f) / valP.measureText(metric))
                c.drawText(metric, x, stripTop + statsH * .55f, valP)
                c.drawText(caption, x, stripTop + statsH * .86f, capP)
            }
        }
        if (config.showBranding) {
            val brand = "GH Widgets"
            c.drawText(brand, pad, bottom, mono)
            if (config.showProfile) {
                val handle = ellipsize("github.com/$login", mono, width - mono.measureText(brand) - 32f)
                c.drawText(handle, right - mono.measureText(handle), bottom, mono)
            }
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

    private fun headline(config: ShareConfig, stats: Stats, numbers: NumberFormat) = when (config.headline) {
        ShareHeadline.TOTAL -> numbers.format(stats.total) to if (stats.total == 1) "contribution" else "contributions"
        ShareHeadline.STREAK -> "${numbers.format(stats.longestStreak)}d" to "longest streak"
        ShareHeadline.ACTIVE_DAYS -> numbers.format(stats.activeDays) to "active days"
    }

    private fun summaryMetrics(stats: Stats, numbers: NumberFormat) = listOf(
        "Longest streak" to "${numbers.format(stats.longestStreak)}d",
        "Peak month" to (stats.months.maxByOrNull { it.second }?.first?.month
            ?.getDisplayName(TextStyle.SHORT, Locale.getDefault()) ?: "—"),
        "Most active" to (stats.busiestWeekday?.getDisplayName(TextStyle.SHORT, Locale.getDefault()) ?: "—"),
    )

    private class YearGrid(val width: Float, val story: Boolean, val wide: Boolean) {
        private val labelH = if (story) 50f else if (wide) 32f else 40f
        private fun rowHeight(weeks: Int): Float {
            val cell = width / (weeks + (weeks - 1) * GraphPainter.GAP)
            return labelH + cell * (7 + 6 * GraphPainter.GAP)
        }
        val height = if (story) rowHeight(27) + 38f + rowHeight(26) else rowHeight(53)

        fun draw(
            c: Canvas, x: Float, y: Float, data: UserData, design: WidgetDesign,
            config: ShareConfig, theme: PosterTheme, p: Float,
        ) {
            val days = data.contributions.days
            fun row(top: Float, weeks: Int, entries: List<Day>) {
                GraphPainter.draw(c, RectF(x, top, x + width, top + rowHeight(weeks)), entries, GraphPainter.Spec(
                    levels = theme.levels, radiusFraction = theme.cellRadiusFraction,
                    weekStartsMonday = design.weekStartsMonday, weeks = weeks, maxCellPx = 42f,
                    monthLabelPaint = text(if (story) 30f else if (wide) 22f else 24f, theme.textSecondary),
                    monthLabelHeightPx = labelH, cellGlow = cellGlowLambda(config, p),
                    cellGlowColor = if (theme.isDark) Color.WHITE else theme.accent,
                ))
            }
            if (!story) return row(y, 53, days)
            // GraphPainter anchors to the last date. Keep both rows aligned even for sparse histories.
            val latest = days.lastOrNull()?.date ?: java.time.LocalDate.now()
            val split = GraphPainter.weekStart(latest, design.weekStartsMonday).minusWeeks(25)
            val earlier = days.takeWhile { it.date < split }
            val end = split.minusDays(1)
            val first = if (earlier.lastOrNull()?.date == end) earlier else earlier + Day(end, 0, 0)
            row(y, 27, first)
            row(y + rowHeight(27) + 38f, 26, days.drop(earlier.size))
        }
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


    private fun drawStudioPoster(
        c: Canvas, data: UserData, avatar: Bitmap?, config: ShareConfig, theme: PosterTheme,
        stats: Stats, numbers: NumberFormat, bold: (Int) -> Typeface, progress: Float,
    ) {
        val w = config.format.width.toFloat()
        val h = config.format.height.toFloat()
        val wide = config.format == ShareFormat.WIDE
        val story = config.format == ShareFormat.STORY
        val paper = config.template == ShareTemplate.OVERPRINT
        val centered = !wide && (config.template == ShareTemplate.PLANET || config.template == ShareTemplate.WAVEFORM)
        val pad = 56f
        val ink = theme.textPrimary
        val muted = theme.textSecondary
        val accent = theme.accent
        val today = LocalDate.now(ZoneOffset.UTC)
        val counts = studioCounts(data.contributions.days, today)
        c.drawRect(0f, 0f, w, h, Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h, theme.bgTop, theme.bgBottom, Shader.TileMode.CLAMP)
        })
        if (!paper && theme.isDark) {
            val random = java.util.Random(31)
            val star = Paint(Paint.ANTI_ALIAS_FLAG)
            repeat((w * h / 8500).toInt()) {
                star.color = ColorUtils.setAlphaComponent(ink, 45 + random.nextInt(110))
                c.drawCircle(random.nextFloat() * w, random.nextFloat() * h, 1f + random.nextFloat() * 1.8f, star)
            }
        }
        val rule = Paint().apply {
            color = if (paper) ink else ColorUtils.setAlphaComponent(ink, 64)
            strokeWidth = if (paper) 5f else 2f
        }
        val top = if (story) 94f else 42f
        val login = data.profile?.login ?: data.contributions.username
        if (config.showProfile) {
            val name = text(38f, ink, bold = true)
            drawAvatar(c, avatar, login, pad, top, 58f, accent, ink)
            c.drawText(ellipsize("@$login", name, w - 2 * pad - 342f), pad + 76f, top + 42f, name)
        }
        val year = text(35f, ink, bold = true).apply { textAlign = Paint.Align.RIGHT }
        c.drawText("${today.minusYears(1).year} – ${today.year}", w - pad, top + 42f, year)
        if (paper) c.drawLine(pad, top + 80f, w - pad, top + 80f, rule)

        val (value, label) = headline(config, stats, numbers)
        val anchor = if (centered) w / 2 else pad
        val align = if (centered) Paint.Align.CENTER else Paint.Align.LEFT
        val valueY = when (config.format) {
            ShareFormat.STORY -> 461f
            ShareFormat.WIDE -> 411f
            ShareFormat.POST -> 336f
            ShareFormat.SQUARE -> 285f
        }
        val maxWidth = if (wide) w * .4f else w - 2 * pad
        val digits = numberPaint(valueY - top - 36f, ink, bold(800)).apply {
            textAlign = align
            letterSpacing = -.035f
            textSize *= minOf(1f, maxWidth / measureText(value))
        }
        c.drawText(value, anchor, valueY, digits)
        val caption = text(37f, if (paper || !theme.isDark) ink else accent, bold = true).apply {
            textAlign = align
            letterSpacing = .12f
        }
        val captionY = valueY + digits.descent() + 45f
        c.drawText(label.uppercase(Locale.ROOT), anchor, captionY, caption)

        val peak = stats.bestDay?.takeIf { config.showPeakCallout && it.count > 0 }
        val details = buildList {
            if (config.showArchetype && stats.total > 0) add(archetype(stats).badge)
            if (peak != null) add("Peak  ${peak.date.format(DateTimeFormatter.ofPattern("MMM d"))} · ${numbers.format(peak.count)}")
        }
        val footer = h - (if (story) 90f else 38f)
        val detailY = footer - if (config.showStatsStrip) 168f else 0f
        val artBottom = detailY - if (details.isNotEmpty() || config.showBranding) 50f else 0f
        val bounds = if (wide) RectF(w * .455f, top + 90f, w, artBottom)
            else RectF(0f, captionY + 16f, w, artBottom)
        when (config.template) {
            ShareTemplate.SKYLINE -> drawSkylineArt(c, bounds, counts, accent, !theme.isDark, config, progress)
            ShareTemplate.OVERPRINT -> drawOverprintArt(c, bounds, counts, accent, !theme.isDark, config, progress)
            ShareTemplate.PLANET -> drawPlanetArt(c, bounds, counts, accent, !theme.isDark, config, progress)
            ShareTemplate.WAVEFORM -> drawWaveformArt(c, bounds, counts, accent, !theme.isDark, config, progress)
            else -> error("Unsupported studio artwork")
        }
        val note = text(27f, muted, bold = true)
        val brand = if (config.showBranding) "GH Widgets" else ""
        val room = w - 2 * pad - note.measureText(brand) - 20f
        c.drawText(ellipsize(details.joinToString("    /    "), note, room), pad, detailY, note)
        note.textAlign = Paint.Align.RIGHT
        c.drawText(brand, w - pad, detailY, note)
        if (!config.showStatsStrip) return

        c.drawLine(pad, footer - 128f, w - pad, footer - 128f, rule)
        val metrics = listOf(
            "Contributions" to stats.total, "Active days" to stats.activeDays,
            "Best streak" to stats.longestStreak, "Current streak" to stats.currentStreak,
        ).filterIndexed { i, _ -> i != when (config.headline) {
            ShareHeadline.TOTAL -> 0
            ShareHeadline.ACTIVE_DAYS -> 1
            ShareHeadline.STREAK -> 2
        } }
        val columnWidth = (w - 2 * pad) / 3 - 16f
        metrics.forEachIndexed { i, (title, count) ->
            val x = pad + i * (w / 2 - pad)
            val alignment = listOf(Paint.Align.LEFT, Paint.Align.CENTER, Paint.Align.RIGHT)[i]
            val metric = numbers.format(count) + if (title.endsWith("streak")) "d" else ""
            val paint = numberPaint(56f, ink, bold(700)).apply {
                textAlign = alignment
                textSize *= minOf(1f, columnWidth / measureText(metric))
            }
            c.drawText(metric, x, footer - 51f, paint)
            c.drawText(title, x, footer, text(32f, muted).apply { textAlign = alignment })
        }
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

        val grid = YearGrid(w - 2 * pad, story, wide)
        val baseTop = when {
            story -> 816f
            wide -> 398f
            else -> h * .50f
        }
        val footY = h - (if (story) 88f else if (wide) 32f else 48f)
        val statSize = when {
            story -> 86f
            wide -> 54f
            else -> h * .066f
        }
        val statsBase = footY - (if (story) 116f else if (wide) 62f else h * .092f)
        val stripY = statsBase - statSize * 1.27f - (if (story) 64f else if (wide) 40f else 56f)
        val ruleY = if (config.showStatsStrip) stripY else footY - caption.textSize * 1.8f
        val graphTop = baseTop + (ruleY - stripY) * .48f
        grid.draw(c, pad, graphTop, data, design, config, theme, p)
        val graphBottom = graphTop + grid.height
        val peakY = graphBottom + minOf((ruleY - graphBottom) * .55f, caption.textSize * 3f) + caption.textSize * .3f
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
        val story = config.format == ShareFormat.STORY
        val wide = config.format == ShareFormat.WIDE
        val pad = 64f
        val top = if (story) 102f else if (wide) 48f else 64f
        val bottom = h - top
        val small = if (story) 30f else if (wide) 24f else 26f
        val contentBottom = bottom - if (config.showBranding) small * 2.8f else 0f
        val gridH = contentBottom - top
        val days = data.contributions.days.takeLast(371)
        // Choose the column count from the available aspect ratio, then align to the right margin.
        val ribbonW = w * (if (wide) .45f else if (story) .36f else .40f)
        val count = days.size.coerceAtLeast(1)
        val cols = kotlin.math.sqrt(count * ribbonW / gridH).roundToInt().coerceAtLeast(1)
        val rows = (count + cols - 1) / cols
        val pitch = minOf(ribbonW / cols, gridH / rows)
        val gap = pitch * .17f
        val cellSize = pitch - gap
        val startX = w - pad - pitch * cols + gap
        val startY = top + (gridH - pitch * rows + gap) / 2
        val leftEnd = startX - (if (wide) 88f else 52f)
        val room = leftEnd - pad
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
            if (config.showPeakCallout && stats.bestDay?.date == day.date) {
                c.drawRoundRect(x - 3f, y - 3f, x + cellSize + 3f, y + cellSize + 3f, r + 2f, r + 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 4f
                    color = Color.WHITE
                })
            }
        }

        val login = data.profile?.login ?: data.contributions.username
        val name = data.profile?.displayName ?: login
        val ink = theme.textPrimary
        val muted = theme.textSecondary
        val cap = text(small, muted)
        val headerH = if (config.showProfile) small * 3.3f else 0f
        if (config.showProfile) {
            drawAvatar(c, avatar, name, pad, top, headerH, theme.accent, ink)
            val x = pad + headerH + 20f
            val nameP = text(small * 1.35f, ink, bold = true)
            c.drawText(ellipsize(name, nameP, leftEnd - x), x, top + headerH * .43f, nameP)
            c.drawText(ellipsize("@$login", cap, leftEnd - x), x, top + headerH * .86f, cap)
        }
        val metrics = buildList {
            if (config.showStatsStrip) addAll(summaryMetrics(stats, numbers))
            if (config.showPeakCallout) stats.bestDay?.let { day ->
                val date = day.date.format(DateTimeFormatter.ofPattern("MMM d"))
                add("Peak day" to "$date · ${numbers.format(day.count)}")
            }
        }
        val step = gridH * .106f
        val statsTop = contentBottom - metrics.size * step
        val rule = Paint().apply { color = ColorUtils.setAlphaComponent(muted, 95); strokeWidth = 2f }
        metrics.forEachIndexed { i, (key, value) ->
            val y = statsTop + i * step
            c.drawLine(pad, y, leftEnd, y, rule)
            val valP = numberPaint(small * 1.6f, ink, bold(700)).apply {
                textAlign = Paint.Align.RIGHT
                textSize *= minOf(1f, (room - cap.measureText(key) - 22f) / measureText(value))
            }
            val base = y + step * .64f
            c.drawText(key, pad, base, cap)
            c.drawText(value, leftEnd, base, valP)
        }

        val (value, label) = headline(config, stats, numbers)
        val area = statsTop - top - headerH
        val badgeH = if (config.showArchetype) small * 2.9f else 0f
        val hero = numberPaint(minOf((area - badgeH) * .46f, room * .42f), ink, bold(800)).apply {
            letterSpacing = -.03f
            textSize *= minOf(1f, room / measureText(value))
        }
        val eyebrow = text(small * .9f, theme.accent, bold = true, mono = true)
        val sub = text(small * 1.35f, muted)
        val blockH = small * 3.4f + hero.descent() - hero.ascent() + badgeH
        val y = top + headerH + (area - blockH) / 2 + small
        c.drawText("${Year.now().value} IN COMMITS", pad, y, eyebrow)
        val baseline = y + small * .55f - hero.ascent()
        c.drawText(value, pad, baseline, hero)
        val labelY = baseline + hero.descent() + small * 1.2f
        c.drawText(label, pad, labelY, sub)
        if (config.showArchetype) {
            val arch = archetype(stats)
            c.drawText(arch.badge, pad, labelY + small * 1.65f, eyebrow)
            val note = text(small * .85f, muted)
            c.drawText(ellipsize(arch.subtitle, note, room), pad, labelY + small * 2.82f, note)
        }
        if (config.showBranding) {
            val footer = text(small * .9f, muted, mono = true)
            c.drawText("GH Widgets", pad, bottom, footer)
            if (config.showProfile) {
                val handle = ellipsize("github.com/$login", footer, w - 2 * pad - footer.measureText("GH Widgets") - 32f)
                c.drawText(handle, w - pad - footer.measureText(handle), bottom, footer)
            }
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
        val isLight = if (bgPreset != ShareBgPreset.AUTO) bgPreset.light else
            template == ShareTemplate.CLEAN_LIGHT || template == ShareTemplate.LETTERPRESS || template == ShareTemplate.OVERPRINT
        val effectiveDesign = design.copy(
            paletteId = dotPaletteId ?: design.paletteId,
            background = if (isLight) Background.LIGHT else Background.DARK,
            opacity = 100,
        )
        val palette = Palettes.colors(context, effectiveDesign, dark = !isLight)
        val cellR = cellShapeOverride?.radiusFraction
        val base = when (template) {
            ShareTemplate.SKYLINE, ShareTemplate.OVERPRINT, ShareTemplate.PLANET, ShareTemplate.WAVEFORM -> {
                val (bg, accent) = when (template) {
                    ShareTemplate.OVERPRINT -> 0xFFF6F1E5.toInt() to 0xFFFF471C.toInt()
                    ShareTemplate.PLANET -> 0xFF0D0920.toInt() to 0xFFC4A2FF.toInt()
                    ShareTemplate.WAVEFORM -> 0xFF05090F.toInt() to 0xFF72FFBC.toInt()
                    else -> 0xFF061011.toInt() to 0xFF72FFBC.toInt()
                }
                val ink = if (isLight) 0xFF181813.toInt() else 0xFFFCFCFF.toInt()
                val muted = if (isLight) 0xFF544F48.toInt() else 0xFFC0CACE.toInt()
                PosterTheme(bg, bg, bg, muted, ink, muted, if (dotPaletteId == null) accent else palette.accent,
                    palette.levels, !isLight, 0f)
            }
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
                tileBg = if (base.isDark == bgPreset.light) {
                    if (bgPreset.light) 0xEFFFFFFF.toInt() else 0x66000000
                } else base.tileBg,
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

    internal fun ellipsize(s: String, paint: TextPaint, maxWidth: Float): String {
        if (paint.measureText(s) <= maxWidth) return s
        val suffix = "…"
        if (paint.measureText(suffix) > maxWidth) return ""
        // Fit complete graphemes using the same paint and letter spacing as Canvas.
        val boundaries = BreakIterator.getCharacterInstance().apply { setText(s) }
        var low = 0
        var high = s.length
        while (low + 1 < high) {
            val mid = (low + high) / 2
            if (paint.measureText(s.substring(0, mid) + suffix) <= maxWidth) low = mid else high = mid
        }
        var end = boundaries.preceding(low + 1)
        while (end > 0 && paint.measureText(s.substring(0, end) + suffix) > maxWidth) {
            end = boundaries.previous()
        }
        return s.substring(0, end.coerceAtLeast(0)).trimEnd() + suffix
    }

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
