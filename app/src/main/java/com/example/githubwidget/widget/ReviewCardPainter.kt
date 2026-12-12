package com.example.githubwidget.widget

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
import com.example.githubwidget.data.ReviewInboxState
import com.example.githubwidget.data.ReviewRequest
import com.example.githubwidget.data.ReviewResults
import com.example.githubwidget.design.Corners
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.design.WidgetLayout
import com.example.githubwidget.design.WidgetStyleRenderer
import com.example.githubwidget.design.WidgetStyleTokens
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

    fun draw(
        canvas: Canvas,
        scale: Float,
        width: Float,
        height: Float,
        design: WidgetDesign,
        inbox: ReviewInboxState?,
        isDark: Boolean = true,
        styleRenderer: WidgetStyleRenderer? = null,
        styleTokens: WidgetStyleTokens? = null,
    ) {
        if (width < 1f || height < 1f) return
        val save = canvas.save()
        canvas.scale(scale, scale)
        try {
            Card(canvas, width, height, design, inbox, isDark, styleRenderer, styleTokens).draw()
        } finally {
            canvas.restoreToCount(save)
        }
    }

    private class Card(
        val canvas: Canvas,
        val width: Float,
        val height: Float,
        val design: WidgetDesign,
        val inbox: ReviewInboxState?,
        val isDark: Boolean,
        val styleRenderer: WidgetStyleRenderer?,
        val styleTokens: WidgetStyleTokens?,
    ) {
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
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        fun draw() {
            val radius = if (design.corners == Corners.SHARP) 0f else minOf(styleTokens?.cornerRadiusOverrideDp ?: design.corners.dp, height * .2f, width * .2f)
            val bounds = RectF(0f, 0f, width, height)
            canvas.clipPath(Path().apply { addRoundRect(bounds, radius, radius, Path.Direction.CW) })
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
            val requests = orderedRequests(inbox)
            if (requests.isEmpty()) {
                line(design.layout.label, pad, pad + 13f, interior, 13f, bold = true)
                val status = when {
                    inbox == null || inbox.username.isBlank() -> "Connect a GitHub profile"
                    inbox.failed && inbox.results == null -> "Couldn’t check GitHub"
                    inbox.results == null -> "Checking GitHub…"
                    inbox.results.total == 0 -> "All caught up"
                    else -> "Open GitHub to see requests"
                }
                line(status, pad, maxOf(height * .64f, pad + 30f), interior, 17f)
            } else if (next) {
                drawNext(requests.first(), inbox?.results?.total ?: requests.size)
            } else {
                drawQueue(queueRows(inbox, height))
            }
        }

        private fun drawNext(request: ReviewRequest, total: Int) {
            header("UP NEXT", total, true)
            val footer = height - pad - 9f
            val hasFooter = footer - pad >= 53f
            val author = request.author?.takeIf { it.isNotBlank() && height >= 116f }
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
                val lines = (room / titlePaint.fontSpacing).toInt().coerceIn(1, 4)
                val layout = StaticLayout.Builder.obtain(request.title, 0, request.title.length, titlePaint, interior.toInt().coerceAtLeast(1))
                    .setIncludePad(false).setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).build()
                canvas.save()
                canvas.translate(pad, top + (room - layout.height).coerceAtLeast(0f) / 2f)
                layout.draw(canvas)
                canvas.restore()
            }
            if (author != null) {
                paint.typeface = Typeface.DEFAULT
                paint.textSize = 10f
                val w = minOf(interior, paint.measureText(author) + 30f)
                val y = bottom + 12f
                rounded(pad, y - 9f, pad + w, y + 9f, 9f, tile)
                val avatar = tint(tile, accent, .32f)
                initials(author, pad + 9f, y, 8f, avatar, readable(primary, avatar))
                line(author, pad + 21f, y + 3.5f, w - 25f, 10f, readable(primary, tile))
            }
            if (hasFooter) {
                hairline(footer - 13f)
                val badge = age(request)?.let { pill(it, right, footer, interior * .35f, base) } ?: 0f
                line(repo(request), pad, footer + 3.5f, interior - badge - 5f, 10f, quiet, mono = true)
            }
        }

        private fun header(label: String, total: Int, branch: Boolean) {
            val y = pad + 8f
            val badge = pill(if (branch) "$total OPEN" else "$total", right, y, interior * .4f, base)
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
            paint.typeface = Typeface.MONOSPACE
            val tracking = .8f
            val size = minOf(10f, ((right - badge - 4f - x) / label.length - tracking) / .61f)
            if (size < 5f) return
            paint.textSize = size
            paint.color = quiet
            for (letter in label) {
                val glyph = letter.toString()
                canvas.drawText(glyph, x, y + paint.textSize * .35f, paint)
                x += paint.measureText(glyph) + tracking
            }
            if (!branch && inbox?.failed == true) {
                line("Last check", x + 5f, y + 3f, right - badge - x - 10f, 9f, quiet)
            }
        }

        private fun drawQueue(requests: List<ReviewRequest>) {
            header("REVIEW QUEUE", inbox?.results?.total ?: requests.size, false)
            val row = height / (requests.size + 1)
            requests.forEachIndexed { index, request ->
                val top = (index + 1) * row
                val middle = top + row / 2f
                val surface = if (index == 0) tile else base
                if (index == 0) {
                    val inset = pad * .48f
                    rounded(inset, top + 1f, width - inset, top + row - 2f, 8f, tint(tile, primary, .18f))
                    rounded(inset + 1f, top + 2f, width - inset - 1f, top + row - 3f, 7f, tile)
                    rounded(inset + 2f, top + 8f, inset + 5f, top + row - 9f, 1.5f, readable(accent, tile))
                } else hairline(top)
                var left = pad + 4f
                if (interior >= 118f && row >= 30f) {
                    val avatar = tint(surface, accent, .22f)
                    initials(request.author ?: request.repository.substringAfter('/'), left + 10f, middle, 10f,
                        avatar, readable(primary, avatar))
                    left += 26f
                }
                val badge = age(request)?.let { pill(it, right, middle, interior * .28f, surface) } ?: 0f
                val space = right - left - badge - 4f
                line(request.title, left, middle + if (row >= 34f) -1f else 4f, space, 13f, readable(primary, surface), bold = true)
                if (row >= 34f) line(repo(request), left, middle + 12f, space, 10f, readable(secondary, surface), mono = true)
            }
        }

        private fun pill(label: String, end: Float, y: Float, limit: Float, surface: Int): Float {
            paint.typeface = Typeface.MONOSPACE
            paint.textSize = 9f
            val w = minOf(limit, paint.measureText(label) + 12f)
            val fill = tint(surface, accent, .16f)
            rounded(end - w, y - 8f, end, y + 8f, 8f, fill)
            line(label, end - w + 6f, y + 3f, w - 12f, 9f, readable(accent, fill), mono = true)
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
            val initials = author.take(2).uppercase(java.util.Locale.ROOT)
            paint.typeface = Typeface.DEFAULT_BOLD
            paint.textSize = 9f
            paint.color = foreground
            canvas.drawText(initials, x - paint.measureText(initials) / 2f, y + 3f, paint)
        }

        private fun repo(request: ReviewRequest) = "${request.repository.substringAfter('/')} #${request.number}"

        private fun age(request: ReviewRequest): String? {
            val opened = request.openedAt ?: return null
            val minutes = ((now.epochSecond - opened.epochSecond) / 60).coerceAtLeast(1)
            return when {
                minutes >= 1_440 -> "${minutes / 1_440}d"
                minutes >= 60 -> "${minutes / 60}h"
                else -> "${minutes}m"
            }
        }

        private fun line(value: String, x: Float, y: Float, space: Float, size: Float, color: Int = textColor,
                         bold: Boolean = false, mono: Boolean = false) {
            if (space <= 0f || y > height) return
            paint.typeface = if (mono) Typeface.MONOSPACE else if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            paint.textSize = size
            paint.color = color
            val shown = WidgetRenderer.ellipsize(value, paint, space)
            canvas.drawText(shown, x, y, paint)
        }
    }
}
