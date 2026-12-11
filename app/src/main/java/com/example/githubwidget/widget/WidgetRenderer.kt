package com.example.githubwidget.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.StaticLayout
import android.text.TextUtils
import androidx.core.graphics.ColorUtils
import com.example.githubwidget.data.ReviewInboxState
import com.example.githubwidget.data.Stats
import com.example.githubwidget.data.UserData
import com.example.githubwidget.data.SampleData
import com.example.githubwidget.design.Background
import com.example.githubwidget.design.NumberFont
import com.example.githubwidget.design.ColorSet
import com.example.githubwidget.design.Palettes
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.design.WidgetLayout
import com.example.githubwidget.design.WidgetStyleRegistry
import com.example.githubwidget.design.WidgetStyleRenderer
import com.example.githubwidget.design.WidgetStyleTokens
import java.text.NumberFormat
import java.time.LocalDate
import kotlin.math.sqrt

/**
 * Paints the whole widget into one bitmap. The home-screen widget and the
 * in-app preview both use this, so they always look identical.
 *
 * Sizes are in dp; everything adapts to the space — small widgets drop
 * secondary text before the graph ever gets cramped.
 */
object WidgetRenderer {

    /** What to draw when there's no real data yet. */
    enum class Placeholder { NONE, SIGNED_OUT, LOADING, FAILED }

    /** Keeps bitmaps under the RemoteViews memory budget on every device. */
    private const val MAX_PIXELS = 1_100_000f

    internal fun contentPaddingDp(width: Float, height: Float): Float =
        (if (width < 180f || height < 100f) 12f else 16f).coerceAtMost(minOf(width, height) / 4f)

    fun render(
        context: Context,
        design: WidgetDesign,
        data: UserData?,
        avatar: Bitmap?,
        widthDp: Float,
        heightDp: Float,
        dark: Boolean,
        placeholder: Placeholder = if (data == null) Placeholder.SIGNED_OUT else Placeholder.NONE,
        font: NumberFont = NumberFont.SYSTEM,
        maxPixels: Int = MAX_PIXELS.toInt(),
        inbox: ReviewInboxState? = null,
        replayElapsedMs: Long? = null,
        weeklyGoalPreviewDate: LocalDate? = null,
    ): Bitmap {
        val density = context.resources.displayMetrics.density
        var scale = density
        val px = widthDp * heightDp * density * density
        val budget = maxPixels.coerceAtLeast(1).toFloat()
        if (px > budget) scale = density * sqrt(budget / px)
        val w = (widthDp * scale).toInt().coerceAtLeast(1)
        val h = (heightDp * scale).toInt().coerceAtLeast(1)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val isDark = when (design.background) {
            Background.AUTO -> dark
            Background.LIGHT -> false
            Background.DARK, Background.BLACK -> true
        }
        val surface = when {
            design.background == Background.BLACK -> 0xFF000000.toInt()
            isDark -> 0xFF15181C.toInt()
            else -> 0xFFF8F9FA.toInt()
        }
        val baseColors = Palettes.colors(context, design, isDark, cardOverride = surface).copy(
            border = if (isDark) 0xFF2C3137.toInt() else 0xFFE0E4E8.toInt(),
            textPrimary = if (isDark) 0xFFF2F4F6.toInt() else 0xFF19212A.toInt(),
            textSecondary = if (isDark) 0xFFABB4BE.toInt() else 0xFF53616E.toInt(),
        )
        val styleRenderer = WidgetStyleRegistry.rendererFor(design.activeStyle)
        val styleTokens = styleRenderer?.resolveTokens(design, baseColors, isDark)
        val colors = styleTokens?.toColorSet(baseColors) ?: baseColors
        val effectiveFont = if (styleTokens?.preferDotMatrixNumbers == true && font == NumberFont.SYSTEM) {
            NumberFont.DOT_MATRIX
        } else {
            font
        }
        if (design.layout.hasReviewColors) {
            ReviewCardPainter.draw(Canvas(bmp), scale, widthDp, heightDp, design, inbox, isDark, styleRenderer, styleTokens)
            return bmp
        }
        if (design.layout == WidgetLayout.STREAK) {
            AuroraStreakPainter.draw(Canvas(bmp), scale, context, design, effectiveFont,
                StreakWidgetPainter.snapshot(data, placeholder), styleRenderer, styleTokens)
            return bmp
        }
        Painter(Canvas(bmp), scale, widthDp, heightDp, design, colors, context, effectiveFont, replayElapsedMs, styleRenderer, styleTokens)
            .draw(data, avatar, placeholder, inbox, weeklyGoalPreviewDate)
        return bmp
    }

    private class Painter(
        val canvas: Canvas,
        val s: Float,
        val wDp: Float,
        val hDp: Float,
        val design: WidgetDesign,
        val colors: ColorSet,
        val context: Context,
        val font: NumberFont,
        val replayElapsedMs: Long?,
        val styleRenderer: WidgetStyleRenderer?,
        val styleTokens: WidgetStyleTokens?,
    ) {
        val numbers: NumberFormat = NumberFormat.getIntegerInstance()
        val seeThrough = design.opacity < 45
        fun dp(v: Float) = v * s

        fun text(sizeSp: Float, color: Int, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = dp(sizeSp)
            this.color = color
            typeface = NumberFont.typeface(context, if (font == NumberFont.DOT_MATRIX) NumberFont.SYSTEM else font, if (bold) 700 else 400)
            if (seeThrough) setShadowLayer(dp(3f), 0f, dp(1f), if (colors.isDark) 0x99000000.toInt() else 0x66FFFFFF)
        }

        fun medium(sizeSp: Float, color: Int) = text(sizeSp, color).apply {
            typeface = NumberFont.typeface(context, if (font == NumberFont.DOT_MATRIX) NumberFont.SYSTEM else font, 500)
        }

        fun numberText(size: Float, color: Int) = text(size, color, bold = true).apply {
            typeface = NumberFont.typeface(context, font, 700)
        }

        fun draw(data: UserData?, avatar: Bitmap?, placeholder: Placeholder, inbox: ReviewInboxState?,
                 weeklyGoalPreviewDate: LocalDate?) {
            drawCard()
            val padDp = (contentPaddingDp(wDp, hDp) * (styleTokens?.paddingScale ?: 1f))
                .coerceAtMost(minOf(wDp, hDp) / 4f)
            val pad = dp(padDp)
            val area = RectF(pad, pad, canvas.width - pad, canvas.height - pad)
            when {
                design.layout == WidgetLayout.PR_INBOX -> drawReviewInbox(area, inbox)
                data == null -> drawPlaceholder(area, placeholder)
                design.layout == WidgetLayout.GRAPH -> drawGraphOnly(area, data)
                design.layout == WidgetLayout.NUMBERS -> drawNumbers(area, data)
                design.layout.isWeeklyGoal || design.layout == WidgetLayout.PROFILE -> {
                    val clip = canvas.save()
                    if (design.layout == WidgetLayout.PROFILE) {
                        val bounds = RectF(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat())
                        val radius = cardRadius(bounds)
                        canvas.clipPath(Path().apply { addRoundRect(bounds, radius, radius, Path.Direction.CW) })
                    }
                    FocusWidgetPainter.draw(canvas, area, s, design, colors, context, font, data, avatar,
                        wDp - 2 * padDp, hDp - 2 * padDp, weeklyGoalPreviewDate)
                    canvas.restoreToCount(clip)
                }
                else -> drawClassic(area, data, avatar)
            }
        }

        private fun drawReviewInbox(area: RectF, inbox: ReviewInboxState?) {
            if (area.isEmpty) return
            val results = inbox?.results
            val newest = results?.requests?.firstOrNull()
            val compact = hDp < 105f
            val mono = text(11f, colors.textSecondary).apply { typeface = Typeface.MONOSPACE }
            val open = text(11f, colors.textPrimary, bold = true)
            val accent = colors.accent.takeIf { ColorUtils.calculateContrast(it, colors.card) >= 3.0 }
                ?: colors.textSecondary
            val markX = area.left + dp(8f)
            val headerY = area.top + dp(12f)

            fun line(value: String, x: Float, baseline: Float, width: Float, paint: TextPaint) {
                if (baseline <= area.bottom && width > 0f) {
                    canvas.drawText(ellipsize(value, paint, width), x, baseline, paint)
                }
            }

            drawPullRequestMark(markX, headerY - dp(4f), accent)
            line("PR INBOX", area.left + dp(22f), headerY, area.width() - dp(22f), mono)

            val title = newest?.title ?: when {
                inbox == null || inbox.username.isBlank() -> "Connect a GitHub profile"
                inbox.failed -> "Inbox unavailable"
                results == null -> "Checking for requests…"
                results.total > 0 -> "Review requests found"
                else -> "All caught up"
            }
            val titlePaint = text(if (compact || wDp < 180f) 16f else 24f, colors.textPrimary, bold = true)
            val titleY = area.top + dp(if (compact) 32f else 42f)
            line(title, area.left, titleY, area.width(), titlePaint)

            val repoY = titleY + dp(16f)
            val footerY = area.bottom - dp(1f)
            if (newest != null) {
                line("${newest.repository} #${newest.number}", area.left, repoY, area.width(), mono)
                newest.excerpt?.let { excerpt ->
                    drawReviewExcerpt(excerpt, RectF(area.left, repoY + dp(10f), area.right, footerY - dp(21f)))
                }
            }

            val footer = when {
                results != null && (results.total > 0 || inbox.failed) -> {
                    val count = "${numbers.format(results.total)} awaiting review"
                    if (inbox.failed) "$count · last check" else count
                }
                else -> null
            }
            if (footer != null && footerY - (if (newest == null) titleY else repoY) >= dp(18f)) {
                val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colors.border
                    strokeWidth = dp(1f)
                }
                canvas.drawLine(area.left, footerY - dp(14f), area.right, footerY - dp(14f), divider)

                val action = "Open PR ↗"
                val openWidth = open.measureText(action)
                val showAction = newest != null && area.width() - openWidth >= dp(155f)
                val footerWidth = if (showAction) area.width() - openWidth - dp(12f) else area.width()
                line(footer, area.left, footerY, footerWidth, mono)
                if (showAction) line(action, area.right - openWidth, footerY, openWidth + dp(1f), open)
            }
        }

        private fun drawPullRequestMark(x: Float, y: Float, accent: Int) {
            val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accent
                style = Paint.Style.STROKE
                strokeWidth = dp(1.25f)
                strokeCap = Paint.Cap.ROUND
            }
            val left = x - dp(3.5f)
            val right = x + dp(3.5f)
            val top = y - dp(4.5f)
            val bottom = y + dp(4.5f)
            val radius = dp(1.65f)
            canvas.drawLine(left, top + radius, left, bottom - radius, ink)
            canvas.drawCircle(left, top, radius, ink)
            canvas.drawCircle(left, bottom, radius, ink)
            canvas.drawCircle(right, bottom, radius, ink)
            canvas.drawPath(Path().apply {
                moveTo(right, bottom - radius)
                lineTo(right, y)
                quadTo(right, top, x, top)
            }, ink)
        }

        private fun drawReviewExcerpt(excerpt: String, area: RectF) {
            val horizontalPadding = dp(10f)
            val verticalPadding = dp(6f)
            val width = (area.width() - 2 * horizontalPadding).toInt()
            val note = text(12f, colors.textSecondary)
            val lineHeight = note.fontMetrics.run { descent - ascent }
            val maxLines = ((area.height() - 2 * verticalPadding) / lineHeight).toInt().coerceIn(0, 2)
            if (width < 1 || maxLines == 0) return
            val layout = StaticLayout.Builder.obtain(excerpt, 0, excerpt.length, note, width)
                .setIncludePad(false).setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END).build()
            val panel = RectF(area.left, area.top, area.right, area.top + layout.height + 2 * verticalPadding)
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ColorUtils.setAlphaComponent(colors.textPrimary, if (colors.isDark) 10 else 9)
            }
            canvas.drawRect(panel, fill)
            fill.color = colors.border
            canvas.drawRect(panel.left, panel.top, panel.left + dp(2f), panel.bottom, fill)
            val state = canvas.save()
            canvas.translate(panel.left + horizontalPadding, panel.top + verticalPadding)
            layout.draw(canvas)
            canvas.restoreToCount(state)
        }

        // ------------------------------------------------------------ card

        private fun cardRadius(rect: RectF): Float {
            val radiusDp = if (design.corners == com.example.githubwidget.design.Corners.SHARP) 0f
                else (styleTokens?.cornerRadiusOverrideDp ?: design.corners.dp)
            return minOf(dp(radiusDp), rect.width() / 2, rect.height() / 2)
        }

        fun drawCard() {
            val rect = RectF(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat())
            val r = cardRadius(rect)
            if (styleRenderer != null && styleTokens != null) {
                styleRenderer.drawCardBackground(canvas, rect, r, s, design, styleTokens)
                styleRenderer.drawCardOverlay(canvas, rect, r, s, design, styleTokens)
                return
            }
            val textured = design.layout == WidgetLayout.PROFILE || design.layout == WidgetLayout.PR_INBOX
            if (design.opacity > 0 && textured && design.background != Background.BLACK) {
                val clip = canvas.save()
                if (r > 0f) canvas.clipPath(Path().apply { addRoundRect(rect, r, r, Path.Direction.CW) })
                ProfileTexture.drawSurface(canvas, rect, colors.card, colors.isDark, design.opacity, s)
                canvas.restoreToCount(clip)
            } else if (design.opacity > 0) {
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = ColorUtils.setAlphaComponent(colors.card, design.opacity * 255 / 100)
                }
                canvas.drawRoundRect(rect, r, r, fill)
            }
            if (design.opacity >= 30) {
                val width = dp(1f)
                rect.inset(width / 2f, width / 2f)
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = width
                    color = colors.border
                }
                canvas.drawRoundRect(rect, r, r, stroke)
            }
        }

        // ------------------------------------------------------------ graph

        fun graph(area: RectF, data: UserData, months: Boolean, maxCellDp: Float = 13f): RectF {
            val labelPaint = if (months) medium(9.5f, colors.textSecondary) else null
            val targetArea = if (styleRenderer != null && styleTokens?.useModularTiles == true && design.opacity > 0 && area.width() > dp(60f) && area.height() > dp(36f)) {
                val tileRadius = minOf(dp(12f), area.height() / 3f)
                val layer = if (design.opacity < 100) canvas.saveLayerAlpha(area, design.opacity * 255 / 100) else null
                styleRenderer.drawTileSurface(canvas, area, tileRadius, s, styleTokens)
                if (layer != null) canvas.restoreToCount(layer)
                val inset = dp(6f)
                RectF(area.left + inset, area.top + inset, area.right - inset, area.bottom - inset)
            } else {
                area
            }
            return GraphPainter.draw(
                canvas, targetArea, data.contributions.days,
                GraphPainter.Spec(
                    levels = colors.levels,
                    radiusFraction = styleTokens?.cellRadiusFractionOverride ?: design.cellShape.radiusFraction,
                    weekStartsMonday = design.weekStartsMonday,
                    weeks = design.range.weeks,
                    maxCellPx = dp(maxCellDp),
                    monthLabelPaint = labelPaint,
                    monthLabelHeightPx = if (months) dp(15f) else 0f,
                    replayElapsedMs = replayElapsedMs,
                ),
            )
        }

        /** Month labels only when the grid would still have comfortable cells. */
        fun roomForMonths(gridHeight: Float) = design.showMonths && gridHeight >= dp(72f)

        // ------------------------------------------------------------ layouts

        fun drawClassic(area: RectF, data: UserData, avatar: Bitmap?) {
            val stats = Stats.from(data.contributions)
            val wantHeader = design.showName || design.showAvatar || design.showTotal
            val wantFooter = design.showStreak || design.showToday
            val headerH = dp(if (hDp < 135f) 22f else 26f)
            val footerH = dp(if (hDp < 135f) 14f else 16f)
            val gap = dp(if (hDp < 135f) 7f else 10f)
            // Drop text rows before the graph gets too small to read.
            val minGrid = dp(38f)
            var header = wantHeader
            var footer = wantFooter
            fun gridH() = area.height() - (if (header) headerH + gap else 0f) - (if (footer) footerH + gap * 0.8f else 0f)
            if (gridH() < minGrid) footer = false
            if (gridH() < minGrid) header = false

            var top = area.top
            if (header) {
                drawHeader(RectF(area.left, top, area.right, top + headerH), data, avatar, stats)
                top += headerH + gap
            }
            val bottom = if (footer) area.bottom - footerH - gap * 0.8f else area.bottom
            val gridArea = RectF(area.left, top, area.right, bottom)
            val grid = graph(gridArea, data, roomForMonths(gridArea.height()))
            if (footer) {
                drawFooter(RectF(grid.left, area.bottom - footerH, grid.right, area.bottom), stats)
            }
        }

        fun drawGraphOnly(area: RectF, data: UserData) {
            graph(area, data, roomForMonths(area.height()), maxCellDp = 16f)
        }

        fun drawNumbers(area: RectF, data: UserData) {
            val stats = Stats.from(data.contributions)
            if (area.width() < dp(150f) && area.height() < dp(72f)) {
                drawBigStats(area, stats, compact = true)
                return
            }
            val wide = area.width() > area.height() * 1.55f
            if (wide) {
                // On very short, narrow widgets the usual minimum column width
                // can exceed the available area. Keep the graph inside the card.
                val gap = dp(12f)
                val colW = (area.width() * 0.36f).coerceIn(dp(96f), dp(170f))
                    .coerceAtMost((area.width() - gap).coerceAtLeast(0f))
                drawBigStats(RectF(area.left, area.top, area.left + colW, area.bottom), stats, compact = area.height() < dp(100f))
                val g = RectF(area.left + colW + gap, area.top, area.right, area.bottom)
                if (!g.isEmpty) graph(g, data, roomForMonths(g.height()) && g.height() > dp(100f))
            } else {
                val statsH = (area.height() * 0.48f).coerceAtMost(dp(92f))
                drawBigStats(RectF(area.left, area.top, area.right, area.top + statsH), stats, compact = true)
                val g = RectF(area.left, area.top + statsH + dp(8f), area.right, area.bottom)
                if (g.height() > dp(24f)) graph(g, data, false)
            }
        }

        // ------------------------------------------------------------ pieces

        fun drawHeader(r: RectF, data: UserData, avatar: Bitmap?, stats: Stats) {
            var left = r.left
            val cy = r.centerY()
            if (design.showAvatar) {
                val size = dp(24f)
                drawAvatar(avatar, data, left, cy - size / 2, size)
                left += size + dp(8f)
            }
            var right = r.right
            if (design.showTotal) {
                val num = numberText(16f, colors.textPrimary)
                val numStr = numbers.format(stats.total)
                val label = text(11f, colors.textSecondary)
                val labelStr = if (r.width() > dp(220f)) " contributions" else ""
                val labelW = label.measureText(labelStr)
                val numW = num.measureText(numStr)
                val base = cy + num.textSize * 0.36f
                canvas.drawText(labelStr, right - labelW, base, label)
                canvas.drawText(numStr, right - labelW - numW, base, num)
                right -= labelW + numW + dp(10f)
            }
            if (design.showName) {
                val p = medium(14f, colors.textPrimary)
                val name = data.profile?.displayName ?: data.contributions.username
                val avail = right - left
                if (avail > dp(24f)) {
                    val shown = ellipsize(name, p, avail)
                    canvas.drawText(shown, left, cy + p.textSize * 0.36f, p)
                }
            }
        }

        fun drawFooter(r: RectF, stats: Stats) {
            val end = r.right
            val parts = buildList {
                if (design.showStreak) add(streakText(stats.currentStreak))
                if (design.showToday) add(todayText(stats.today))
            }
            val p = text(11f, colors.textSecondary)
            val base = r.centerY() - (p.ascent() + p.descent()) / 2
            var x = r.left
            val dot = Paint(Paint.ANTI_ALIAS_FLAG)
            parts.forEachIndexed { i, value ->
                val labelX = x + if (i == 0) 0f else dp(14f)
                val shown = ellipsize(value, p, end - labelX)
                if (shown.isEmpty()) return@forEachIndexed
                if (i > 0) {
                    dot.color = colors.textSecondary
                    canvas.drawCircle(x + dp(7f), r.centerY(), dp(1.25f), dot)
                }
                canvas.drawText(shown, labelX, base, p)
                x = labelX + p.measureText(shown)
            }
            // "Less ▪▪▪▪▪ More" legend on the right when there's plenty of room.
            val legendW = dp(5 * 10f + 4 * 3f)
            val labelP = text(10f, colors.textSecondary)
            val lessW = labelP.measureText("Less ")
            val moreW = labelP.measureText(" More")
            val total = lessW + legendW + moreW
            if (end - x > total + dp(8f)) {
                var lx = end - total
                canvas.drawText("Less", lx, base, labelP)
                lx += lessW
                val cell = dp(10f)
                val cp = Paint(Paint.ANTI_ALIAS_FLAG)
                val cr = cell * design.cellShape.radiusFraction
                for (lvl in 0..4) {
                    cp.color = colors.levels[lvl]
                    val top = r.centerY() - cell / 2
                    canvas.drawRoundRect(RectF(lx, top, lx + cell, top + cell), cr, cr, cp)
                    lx += cell + if (lvl < 4) dp(3f) else 0f
                }
                canvas.drawText(" More", lx, base, labelP)
            }
        }

        fun drawBigStats(r: RectF, stats: Stats, compact: Boolean) {
            val bigSize = if (compact) (r.height() / s * 0.34f).coerceIn(18f, 30f) else 30f
            val big = numberText(bigSize, colors.textPrimary)
            val label = text(11f, colors.textSecondary)
            val small = medium(13f, colors.textPrimary)

            val showTotal = design.showTotal || (!design.showStreak && !design.showToday)
            val showLabel = r.height() >= dp(40f)
            val lines = buildList {
                if (!showTotal || r.height() >= dp(72f)) {
                    if (design.showStreak) add(streakText(stats.currentStreak))
                    if (design.showToday) add(todayText(stats.today))
                }
            }
            // Measure the block so it can be vertically centred.
            val bigH = if (showTotal) big.textSize + (if (showLabel) dp(2f) + label.textSize else 0f) else 0f
            val lineH = small.textSize * 1.45f
            val lineCount = if (compact) minOf(lines.size, 1) else lines.size
            val block = bigH + (if (showTotal && lines.isNotEmpty()) dp(10f) else 0f) + lineCount * lineH
            var y = r.top + ((r.height() - block) / 2f).coerceAtLeast(0f)

            if (showTotal) {
                y += big.textSize * 0.9f
                val total = numbers.format(stats.total)
                canvas.drawText(total, r.left, y, big.fit(r.width(), total))
                if (showLabel) {
                    y += dp(2f) + label.textSize
                    canvas.drawText("contributions this year", r.left, y, label.fit(r.width(), "contributions this year"))
                }
                y += dp(10f)
            }
            if (compact && lines.isNotEmpty()) {
                // One line on small cards: "5 day streak · 1 today", or just the first if it won't fit.
                val joined = lines.joinToString("  ·  ")
                val t = if (small.measureText(joined) <= r.width()) joined else ellipsize(lines[0], small, r.width())
                y += small.textSize
                canvas.drawText(t, r.left, y, small)
            } else {
                lines.forEach {
                    y += lineH
                    canvas.drawText(ellipsize(it, small, r.width()), r.left, y - lineH * 0.3f, small)
                }
            }
        }

        fun TextPaint.fit(width: Float, s: String): TextPaint {
            while (measureText(s) > width && textSize > dp(8f)) textSize -= dp(0.5f)
            return this
        }

        fun drawAvatar(avatar: Bitmap?, data: UserData, x: Float, y: Float, size: Float) {
            val rect = RectF(x, y, x + size, y + size)
            if (avatar != null) {
                val shader = BitmapShader(avatar, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                val m = Matrix()
                m.setRectToRect(
                    RectF(0f, 0f, avatar.width.toFloat(), avatar.height.toFloat()), rect, Matrix.ScaleToFit.FILL,
                )
                shader.setLocalMatrix(m)
                canvas.drawOval(rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { this.shader = shader })
            } else {
                canvas.drawOval(rect, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colors.levels[2] })
                val letter = (data.profile?.displayName ?: data.contributions.username).take(1).uppercase()
                val p = text(12f, colors.textPrimary, bold = true).apply { textAlign = Paint.Align.CENTER }
                canvas.drawText(letter, rect.centerX(), rect.centerY() + p.textSize * 0.36f, p)
            }
        }

        fun drawPlaceholder(area: RectF, placeholder: Placeholder) {
            val title = when (placeholder) {
                Placeholder.LOADING -> "Loading your graph…"
                Placeholder.FAILED -> "Couldn't load GitHub activity"
                else -> "Tap to set up"
            }
            val sub = when (placeholder) {
                Placeholder.LOADING -> "This only takes a moment"
                Placeholder.FAILED -> "Tap to check your connection"
                else -> "Connect your GitHub in one step"
            }
            val t = medium(14f, colors.textPrimary)
            val st = text(11f, colors.textSecondary)
            val showDetails = area.height() > dp(70f)
            var top = area.top
            if (showDetails) {
                canvas.drawText(ellipsize(title, t, area.width()), area.left, top + t.textSize, t)
                canvas.drawText(ellipsize(sub, st, area.width()), area.left, top + t.textSize + dp(6f) + st.textSize, st)
                top += t.textSize + st.textSize + dp(16f)
            } else if (area.height() >= dp(20f)) {
                val status = when (placeholder) {
                    Placeholder.LOADING -> "Loading activity…"
                    Placeholder.FAILED -> "Load failed · tap to retry"
                    else -> "Tap to set up"
                }
                val compact = medium(12f, colors.textPrimary)
                canvas.drawText(ellipsize(status, compact, area.width()),
                    area.left, area.centerY() - (compact.ascent() + compact.descent()) / 2f, compact)
                return
            }
            // A faded sample graph hints at what's coming.
            val faded = colors.copy(levels = colors.levels.map { ColorUtils.setAlphaComponent(it, 90) }.toIntArray())
            val g = RectF(area.left, top, area.right, area.bottom)
            if (g.height() > dp(20f)) {
                GraphPainter.draw(
                    canvas, g, SampleData.contributions.days,
                    GraphPainter.Spec(
                        levels = faded.levels,
                        radiusFraction = design.cellShape.radiusFraction,
                        weekStartsMonday = design.weekStartsMonday,
                        weeks = null,
                        maxCellPx = dp(12f),
                    ),
                )
            }
        }
    }

    /** Shortens [text] with "…" until it fits [width] px; empty if not even "…" fits. */
    fun ellipsize(text: String, paint: Paint, width: Float): String {
        if (paint.measureText(text) <= width) return text
        var end = text.length
        while (end > 0) {
            val candidate = text.substring(0, end).trimEnd() + "…"
            if (paint.measureText(candidate) <= width) return candidate
            end--
        }
        return ""
    }

    fun streakText(days: Int) = when (days) {
        0 -> "No streak yet"
        1 -> "1 day streak"
        else -> "$days day streak"
    }

    fun todayText(count: Int) = when (count) {
        0 -> "None today"
        1 -> "1 today"
        else -> "$count today"
    }

    fun updatedAgo(fetchedAt: Long, now: Long = System.currentTimeMillis()): String {
        val minutes = ((now - fetchedAt) / 60_000).coerceAtLeast(0)
        return when {
            minutes < 1 -> "Updated just now"
            minutes < 60 -> "Updated $minutes min ago"
            minutes < 24 * 60 -> (minutes / 60).toInt().let { if (it == 1) "Updated 1 hour ago" else "Updated $it hours ago" }
            minutes < 48 * 60 -> "Updated yesterday"
            else -> "Updated on " + java.time.Instant.ofEpochMilli(fetchedAt)
                .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                .format(java.time.format.DateTimeFormatter.ofPattern("MMM d", java.util.Locale.getDefault()))
        }
    }
}
