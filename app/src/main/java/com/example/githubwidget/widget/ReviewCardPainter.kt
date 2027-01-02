package com.example.githubwidget.widget

import android.content.Context
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.ColorUtils
import com.example.githubwidget.R
import com.example.githubwidget.data.AppLocale
import com.example.githubwidget.data.ReviewInboxState
import com.example.githubwidget.data.ReviewRequest
import com.example.githubwidget.data.ReviewResults
import com.example.githubwidget.design.Corners
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.design.WidgetLayout
import com.example.githubwidget.design.WidgetStyleRenderer
import com.example.githubwidget.design.WidgetStyleTokens
import java.text.NumberFormat
import java.time.Instant

internal object ReviewCardPainter {
    fun orderedRequests(inbox: ReviewInboxState?) =
        inbox?.results?.requests.orEmpty().sortedBy { it.openedAt ?: Instant.MAX }

    fun queueRows(inbox: ReviewInboxState?, height: Float) =
        orderedRequests(inbox).take((height / 48f).toInt().minus(1).coerceIn(1, 3))

    val example by lazy {
        val now = Instant.now()
        val requests = listOf(
            ReviewRequest("Keep the graph visible after rotation", "octocat/github-widget", "128",
                "https://github.com/octocat/github-widget/pull/128", author = "Maya", openedAt = now.minusSeconds(86_400)),
            ReviewRequest("Add keyboard shortcuts", "octocat/dashboard", "76",
                "https://github.com/octocat/dashboard/pull/76", author = "Dev", openedAt = now.minusSeconds(18_000)),
            ReviewRequest("Make setup easier to follow", "octocat/docs", "42",
                "https://github.com/octocat/docs/pull/42", author = "Sara", openedAt = now.minusSeconds(7_200)),
        )
        ReviewInboxState("octocat", ReviewResults(requests.size, requests, now.toEpochMilli()))
    }

    fun example(context: Context): ReviewInboxState {
        val localized = AppLocale.wrap(context)
        val now = Instant.now()
        val requests = listOf(
            ReviewRequest(localized.getString(R.string.widget_review_example_1), "octocat/github-widget", "128",
                "https://github.com/octocat/github-widget/pull/128", author = "Maya", openedAt = now.minusSeconds(86_400)),
            ReviewRequest(localized.getString(R.string.widget_review_example_2), "octocat/dashboard", "76",
                "https://github.com/octocat/dashboard/pull/76", author = "Dev", openedAt = now.minusSeconds(18_000)),
            ReviewRequest(localized.getString(R.string.widget_review_example_3), "octocat/docs", "42",
                "https://github.com/octocat/docs/pull/42", author = "Sara", openedAt = now.minusSeconds(7_200)),
        )
        return ReviewInboxState("octocat", ReviewResults(requests.size, requests, now.toEpochMilli()))
    }

    fun draw(
        canvas: Canvas,
        scale: Float,
        width: Float,
        height: Float,
        context: Context,
        design: WidgetDesign,
        inbox: ReviewInboxState?,
        isDark: Boolean = true,
        styleRenderer: WidgetStyleRenderer? = null,
        styleTokens: WidgetStyleTokens? = null,
        layer: WidgetRenderer.RenderLayer = WidgetRenderer.RenderLayer.ALL,
    ) {
        if (width < 1f || height < 1f || scale <= 0f) return
        val localized = AppLocale.wrap(context)
        val save = canvas.save()
        canvas.scale(scale, scale)
        try {
            Card(canvas, scale, width, height, localized, design, inbox, isDark, styleRenderer, styleTokens, layer).draw()
        } finally {
            canvas.restoreToCount(save)
        }
    }

    private class Card(
        val canvas: Canvas,
        val scale: Float,
        val width: Float,
        val height: Float,
        val context: Context,
        val design: WidgetDesign,
        val inbox: ReviewInboxState?,
        val isDark: Boolean,
        val styleRenderer: WidgetStyleRenderer?,
        val styleTokens: WidgetStyleTokens?,
        val layer: WidgetRenderer.RenderLayer,
    ) {
        val locale = AppLocale.activeLocale(context)
        val numbers: NumberFormat = NumberFormat.getIntegerInstance(locale)
        val palette = design.reviewColor
        val next = design.layout == WidgetLayout.REVIEW_NEXT
        val base = ColorUtils.setAlphaComponent(styleTokens?.cardColor ?: if (isDark) palette.surface else palette.paper, 255)
        val accent = styleTokens?.accent ?: if (isDark) palette.paper else palette.ink
        val tile = ColorUtils.compositeColors(styleTokens?.surfaceTileColor ?: tint(base, accent, .09f), base)
        val primary = styleTokens?.textPrimary ?: if (isDark) Color.WHITE else palette.ink
        val secondary = styleTokens?.textSecondary ?: tint(primary, base, .28f)
        val textColor = readable(primary, base)
        val quiet = readable(secondary, base)
        val pad = minOf(width * .09f, height * .13f, 18f)
        val right = width - pad
        val interior = right - pad
        val now = Instant.now()
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)

        fun draw() {
            val radius = if (design.corners == Corners.SHARP) 0f else minOf(styleTokens?.cornerRadiusOverrideDp ?: design.corners.dp, height * .2f, width * .2f)
            val bounds = RectF(0f, 0f, width, height)
            canvas.clipPath(Path().apply { addRoundRect(bounds, radius, radius, Path.Direction.CW) })
            if (layer != WidgetRenderer.RenderLayer.FOREGROUND) {
                canvas.drawColor(base)
                if (styleRenderer != null && styleTokens != null) {
                    styleRenderer.drawCardBackground(canvas, bounds, radius, 1f, design, styleTokens)
                    styleRenderer.drawCardOverlay(canvas, bounds, radius, 1f, design, styleTokens)
                }
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1f
                paint.color = styleTokens?.borderColor ?: tint(base, primary, .24f)
                canvas.drawRoundRect(.5f, .5f, width - .5f, height - .5f, radius, radius, paint)
                paint.style = Paint.Style.FILL
                paint.color = tint(base, primary, .35f)
                canvas.drawLine(radius, .5f, width - radius, .5f, paint)
                if (layer == WidgetRenderer.RenderLayer.BACKGROUND) return
            }
            val requests = orderedRequests(inbox)
            if (requests.isEmpty()) {
                line(WidgetStrings.layoutLabel(context, design.layout), pad, pad + 8f, interior, 13f, bold = true)
                val status = context.getString(
                    when {
                        inbox == null || inbox.username.isBlank() -> R.string.widget_connect_profile
                        inbox.failed && inbox.results == null -> R.string.widget_review_check_failed
                        inbox.results == null -> R.string.widget_review_checking
                        inbox.results.total == 0 -> R.string.widget_pr_inbox_empty
                        else -> R.string.widget_review_open_github
                    },
                )
                line(status, pad, minOf(height - pad - 10f, maxOf(height * .64f, pad + 30f)), interior, 17f)
            } else if (next) {
                drawNext(requests.first(), inbox?.results?.total ?: requests.size)
            } else {
                drawQueue(queueRows(inbox, height))
            }
        }

        private fun drawNext(request: ReviewRequest, total: Int) {
            header(context.getString(R.string.widget_review_next_header), total, true)
            val footer = height - pad - 9f
            val hasFooter = footer - pad >= 53f
            val author = request.author?.takeIf { it.isNotBlank() && height >= 116f && interior >= 30f }
            val top = pad + 22f
            val bottom = (if (hasFooter) footer - 17f else height - pad) - if (author != null) 24f else 0f
            val room = bottom - top
            if (room >= 12f) {
                val size = minOf(30f, interior * .115f, room / 1.26f).coerceAtLeast(9f)
                val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = Typeface.DEFAULT_BOLD
                    textSize = size
                    color = textColor
                }
                fun titleLayout(lines: Int) = StaticLayout.Builder.obtain(
                    request.title, 0, request.title.length, titlePaint, interior.toInt().coerceAtLeast(1)
                ).setIncludePad(false).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build()
                var lines = (room / titlePaint.fontSpacing).toInt().coerceIn(1, 4)
                var layout = titleLayout(lines)
                // StaticLayout rounds line metrics; fontSpacing alone can overestimate what fits.
                while (layout.height > room && lines > 1) layout = titleLayout(--lines)
                if (layout.height <= room) {
                    val save = canvas.save()
                    canvas.clipRect(pad, top, right, bottom)
                    canvas.translate(pad, top + (room - layout.height) / 2f)
                    layout.draw(canvas)
                    canvas.restoreToCount(save)
                }
            }
            if (author != null) {
                paint.typeface = Typeface.DEFAULT
                paint.textSize = 10f
                val w = minOf(interior, paint.measureText(singleLine(author)) + 30f)
                val y = bottom + 12f
                rounded(pad, y - 9f, pad + w, y + 9f, 9f, tile)
                val avatar = tint(tile, accent, .32f)
                initials(author, pad + 9f, y, 8f, avatar, readable(primary, avatar))
                line(author, pad + 21f, y, w - 25f, 10f, readable(primary, tile))
            }
            if (hasFooter) {
                hairline(footer - 13f)
                val badge = age(request)?.let { pill(it, right, footer, interior * .35f, base) } ?: 0f
                line(repo(request), pad, footer, interior - badge - (if (badge > 0f) 5f else 0f), 10f, quiet, mono = true)
            }
        }

        private fun header(label: String, total: Int, branch: Boolean, y: Float = pad + 8f) {
            val totalStr = numbers.format(total)
            val badgeLabel = if (branch) context.getString(R.string.widget_review_open_badge, totalStr) else totalStr
            val badge = pill(badgeLabel, right, y, interior * .4f, base)
            var x = pad
            if (branch && interior > 100f) {
                paint.color = readable(accent, base)
                paint.strokeWidth = 1.5f
                canvas.drawLine(x + 2f, y - 4f, x + 2f, y + 4f, paint)
                canvas.drawPath(Path().apply {
                    moveTo(x + 9f, y - 4f)
                    quadTo(x + 9f, y + 2f, x + 2f, y + 2f)
                }, paint.apply { style = Paint.Style.STROKE })
                paint.style = Paint.Style.FILL
                canvas.drawCircle(x + 2f, y - 4f, 2f, paint)
                canvas.drawCircle(x + 9f, y - 4f, 2f, paint)
                canvas.drawCircle(x + 2f, y + 4f, 2f, paint)
                x += 17f
            }
            val available = right - badge - (if (badge > 0f) 4f else 0f) - x
            if (available <= 0f) return
            val useTracking = WidgetStrings.supportsTracking(label)
            paint.typeface = Typeface.MONOSPACE
            paint.textSize = 10f
            paint.letterSpacing = if (useTracking) .08f else 0f
            val measured = paint.measureText(label)
            if (measured > available && useTracking) {
                paint.letterSpacing = 0f
            }
            val adjustedMeasured = paint.measureText(label).coerceAtLeast(1f)
            val size = minOf(10f, 10f * available / adjustedMeasured).coerceAtLeast(6f)
            paint.textSize = size
            paint.color = quiet
            val drawnText = if (paint.measureText(label) > available) {
                TextUtils.ellipsize(singleLine(label), paint, available, TextUtils.TruncateAt.END).toString()
            } else {
                label
            }
            canvas.drawText(drawnText, x, centeredBaseline(y), paint)
            val labelEnd = x + paint.measureText(drawnText)
            paint.letterSpacing = 0f
            if (!branch && inbox?.failed == true) {
                line(context.getString(R.string.widget_review_last_check), labelEnd + 5f, y, right - badge - labelEnd - 10f, 9f, quiet)
            }
        }

        private fun drawQueue(requests: List<ReviewRequest>) {
            // LinearLayout assigns each weight=1 child a truncated share of the remaining
            // pixels. Include its empty header child and carry the remainder to later rows.
            val count = requests.size + 1
            var remaining = (height * scale).toInt().coerceAtLeast(1)
            val edges = FloatArray(count + 1)
            var consumed = 0
            for (index in 0 until count) {
                val pixels = remaining / (count - index)
                consumed += pixels
                remaining -= pixels
                edges[index + 1] = consumed / scale
            }
            header(context.getString(R.string.widget_review_queue_header), inbox?.results?.total ?: requests.size, false, edges[1] / 2f)
            requests.forEachIndexed { index, request ->
                val top = edges[index + 1]
                val bottom = edges[index + 2]
                val row = bottom - top
                val middle = (top + bottom) / 2f
                if (index > 0) hairline(top)
                val save = canvas.save()
                canvas.clipRect(0f, top, width, bottom)
                val surface = if (index == 0) tile else base
                if (index == 0 && row >= 20f) {
                    val inset = pad * .48f
                    rounded(inset, top + 1f, width - inset, bottom - 2f, 8f, tint(tile, primary, .18f))
                    rounded(inset + 1f, top + 2f, width - inset - 1f, bottom - 3f, 7f, tile)
                    rounded(inset + 2f, top + 8f, inset + 5f, bottom - 8f, 1.5f, readable(accent, tile))
                }
                var left = pad + 4f
                if (interior >= 118f && row >= 30f) {
                    val avatar = tint(surface, accent, .22f)
                    initials(request.author ?: request.repository.substringAfter('/'), left + 10f, middle, 10f,
                        avatar, readable(primary, avatar))
                    left += 26f
                }
                val badge = age(request)?.let { pill(it, right, middle, interior * .28f, surface) } ?: 0f
                val space = right - left - badge - (if (badge > 0f) 4f else 0f)
                if (row >= 34f) {
                    paint.typeface = Typeface.DEFAULT_BOLD
                    paint.textSize = 13f
                    val titleHeight = paint.fontMetrics.let { it.descent - it.ascent }
                    paint.typeface = Typeface.MONOSPACE
                    paint.textSize = 10f
                    val repoHeight = paint.fontMetrics.let { it.descent - it.ascent }
                    val gap = 2f
                    val textTop = middle - (titleHeight + gap + repoHeight) / 2f
                    line(request.title, left, textTop + titleHeight / 2f, space, 13f, readable(primary, surface), bold = true)
                    line(repo(request), left, textTop + titleHeight + gap + repoHeight / 2f,
                        space, 10f, readable(secondary, surface), mono = true)
                } else {
                    line(request.title, left, middle, space, 13f, readable(primary, surface), bold = true)
                }
                canvas.restoreToCount(save)
            }
        }

        private fun pill(label: String, end: Float, y: Float, limit: Float, surface: Int): Float {
            paint.typeface = Typeface.MONOSPACE
            paint.textSize = 9f
            if (limit < paint.measureText("\u2026") + 12f) return 0f
            val w = minOf(limit, paint.measureText(label) + 12f)
            val fill = tint(surface, accent, .16f)
            rounded(end - w, y - 8f, end, y + 8f, 8f, fill)
            line(label, end - w + 6f, y, w - 12f, 9f, readable(accent, fill), mono = true)
            return w
        }

        private fun hairline(y: Float) {
            paint.color = styleTokens?.innerBorderColor ?: tint(base, primary, .18f)
            paint.strokeWidth = 1f
            canvas.drawLine(pad, y, right, y, paint)
        }

        private fun rounded(l: Float, t: Float, r: Float, b: Float, radius: Float, color: Int) {
            paint.color = color
            canvas.drawRoundRect(l, t, r, b, radius, radius, paint)
        }

        private fun tint(background: Int, foreground: Int, fraction: Float) =
            ColorUtils.blendARGB(background, ColorUtils.setAlphaComponent(foreground, 255), fraction)

        private fun readable(preferred: Int, surface: Int): Int {
            val opaque = ColorUtils.setAlphaComponent(preferred, 255)
            if (ColorUtils.calculateContrast(opaque, surface) >= 4.5) return opaque
            return if (ColorUtils.calculateContrast(Color.WHITE, surface) >= 4.5) Color.WHITE else Color.BLACK
        }

        private fun initials(author: String, x: Float, y: Float, radius: Float, background: Int, foreground: Int) {
            paint.color = background
            canvas.drawCircle(x, y, radius, paint)
            val name = singleLine(author).trim()
            val initials = name.substring(0, name.offsetByCodePoints(0, minOf(2, name.codePointCount(0, name.length))))
                .uppercase(locale)
            paint.typeface = Typeface.DEFAULT_BOLD
            paint.textSize = 9f
            paint.color = foreground
            val available = radius * 1.5f
            val measured = paint.measureText(initials)
            if (measured > available) paint.textSize *= available / measured
            canvas.drawText(initials, x - paint.measureText(initials) / 2f, centeredBaseline(y), paint)
        }

        private fun repo(request: ReviewRequest) = "${request.repository.substringAfter('/')} #${request.number}"

        private fun age(request: ReviewRequest): String? {
            val opened = request.openedAt ?: return null
            val minutes = ((now.epochSecond - opened.epochSecond) / 60).coerceAtLeast(1)
            return when {
                minutes >= 1_440 -> context.getString(R.string.widget_age_days, numbers.format(minutes / 1_440))
                minutes >= 60 -> context.getString(R.string.widget_age_hours, numbers.format(minutes / 60))
                else -> context.getString(R.string.widget_age_minutes, numbers.format(minutes))
            }
        }

        private fun centeredBaseline(center: Float): Float =
            paint.fontMetrics.let { center - (it.ascent + it.descent) / 2f }

        private fun singleLine(value: String) = value.replace(Regex("[\\r\\n\\t\\u2028\\u2029]+"), " ")

        // y is the visual center of the text's ascent/descent box, not its baseline.
        private fun line(value: String, x: Float, y: Float, space: Float, size: Float, color: Int = textColor,
                         bold: Boolean = false, mono: Boolean = false) {
            if (space <= 0f || y > height) return
            paint.typeface = if (mono) Typeface.MONOSPACE else if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            paint.textSize = size
            paint.color = color
            val shown = TextUtils.ellipsize(singleLine(value), paint, space, TextUtils.TruncateAt.END).toString()
            canvas.drawText(shown, x, centeredBaseline(y), paint)
        }
    }
}
