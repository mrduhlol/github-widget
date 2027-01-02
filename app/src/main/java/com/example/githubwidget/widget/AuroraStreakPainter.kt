package com.example.githubwidget.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import androidx.core.graphics.ColorUtils
import com.example.githubwidget.R
import com.example.githubwidget.data.AppLocale
import com.example.githubwidget.design.Corners
import com.example.githubwidget.design.NumberFont
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.design.WidgetStyleRenderer
import com.example.githubwidget.design.WidgetStyleTokens
import java.text.NumberFormat
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The streak instrument: tracked eyebrow + status pill, a heroic tabular count with a
 * geometric flame mark, and a 7-segment momentum bar for the last week.
 *
 * Uses the same calendar snapshot at every widget size. The aurora accent only ever
 * touches pixels while the streak is ACTIVE, so every other state renders identically
 * whatever accent the user picked.
 */
internal object AuroraStreakPainter {
    private const val SEGMENTS = 7
    private const val PENDING_INK = 0xFFE3B341.toInt()
    private const val FLAME_ASPECT = .78f

    fun draw(
        canvas: Canvas,
        scale: Float,
        context: Context,
        design: WidgetDesign,
        font: NumberFont,
        snapshot: StreakWidgetPainter.Snapshot,
        styleRenderer: WidgetStyleRenderer? = null,
        styleTokens: WidgetStyleTokens? = null,
        layer: WidgetRenderer.RenderLayer = WidgetRenderer.RenderLayer.ALL,
    ) {
        val save = canvas.save()
        canvas.scale(scale, scale)
        val width = canvas.width / scale
        val height = canvas.height / scale
        val hairline = 1f / scale
        val state = snapshot.state
        val active = state == StreakWidgetPainter.State.ACTIVE
        val pending = state == StreakWidgetPainter.State.PENDING

        // ── Palette ────────────────────────────────────────────────────────────
        val primary = styleTokens?.textPrimary ?: 0xFFF2F4F6.toInt()
        val muted = styleTokens?.textSecondary ?: 0xFFABB4BE.toInt()
        val surface = styleTokens?.cardColor ?: 0xFF15181C.toInt()
        val ground = ColorUtils.setAlphaComponent(surface, 255)
        val darkGround = ColorUtils.calculateLuminance(ground) < .4
        // Only resolved (and only ever painted) while ACTIVE.
        val glowInk = if (active) readable(styleTokens?.accent ?: design.auroraColor.accent, ground, 3.0) else muted
        val accentInk = if (active) readable(glowInk, ground, 4.5) else muted
        val presence = (design.opacity / 100f).coerceIn(0f, 1f)

        // ── Geometry ───────────────────────────────────────────────────────────
        val sharp = design.corners == Corners.SHARP
        val radiusDp = if (sharp) 0f else (styleTokens?.cornerRadiusOverrideDp ?: design.corners.dp)
        val radius = minOf(radiusDp, width / 2, height / 2).coerceAtLeast(0f)
        val bounds = RectF(0f, 0f, width, height)
        val cardPath = Path().apply { addRoundRect(bounds, radius, radius, Path.Direction.CW) }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val pad = WidgetRenderer.contentPaddingDp(width, height)
            .coerceAtMost(minOf(width, height) * .2f)
        val left = pad
        val top = pad
        val cw = (width - 2 * pad).coerceAtLeast(1f)
        val ch = (height - 2 * pad).coerceAtLeast(1f)
        val right = left + cw
        val bottom = top + ch
        val compact = ch < 64f
        val tier = when {
            compact -> 0
            ch < 200f -> 1
            else -> 2
        }
        fun t(c: Float, r: Float, l: Float) = when (tier) { 0 -> c; 1 -> r; else -> l }
        val stacked = ch >= 160f && ch >= cw * 1.45f

        val localizedContext = AppLocale.wrap(context)
        val locale = AppLocale.activeLocale(localizedContext)
        val numbers = NumberFormat.getIntegerInstance(locale)
        val labelFace = NumberFont.typeface(localizedContext, if (font == NumberFont.DOT_MATRIX) NumberFont.SYSTEM else font, 600)
        val heroFace = NumberFont.typeface(localizedContext, font, 700)

        // Top row: status pill (right) and tracked eyebrow (left).
        val statusLabel = localizedContext.getString(
            when (state) {
                StreakWidgetPainter.State.ACTIVE -> R.string.widget_streak_status_active
                StreakWidgetPainter.State.PENDING -> R.string.widget_streak_status_pending
                StreakWidgetPainter.State.BROKEN -> R.string.widget_streak_status_ended
                StreakWidgetPainter.State.ZERO -> R.string.widget_streak_status_zero
                StreakWidgetPainter.State.CHECKING -> R.string.widget_streak_status_syncing
                StreakWidgetPainter.State.FAILED -> R.string.widget_streak_status_offline
                StreakWidgetPainter.State.SETUP -> R.string.widget_streak_status_setup
            },
        )
        val pillText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = labelFace
            textSize = t(7f, 9f, 10f)
            letterSpacing = if (WidgetStrings.supportsTracking(statusLabel)) .1f else 0f
        }
        val hasDot = active || pending
        var pillH = pillText.textSize * if (compact) 1.9f else 2.05f
        var dotR = pillText.textSize * .27f
        var padX = pillText.textSize * if (compact) .8f else .95f
        var dotGap = if (hasDot) dotR * 2f + pillText.textSize * .5f else 0f
        var pillW = padX * 2 + dotGap + pillText.measureText(statusLabel)
        if (pillW > cw) {
            val k = cw / pillW
            pillText.textSize *= k; pillH *= k; dotR *= k; padX *= k; dotGap *= k
            pillW = cw
        }
        val pillRect = RectF(right - pillW, top, right, top + pillH)
        val rowCenter = top + pillH / 2f
        val eyebrowText = localizedContext.getString(R.string.widget_streak_eyebrow)
        val eyebrow = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = labelFace
            textSize = t(7.5f, 10f, 11f)
            letterSpacing = if (WidgetStrings.supportsTracking(eyebrowText)) .22f else 0f
            color = muted
        }
        val showEyebrow = eyebrow.measureText(eyebrowText) <= cw - pillW - 6f

        // Bottom: momentum bar (+ caption row when there is room).
        val segH = t(2.5f, 5f, 6f)
        val segGap = minOf(t(2f, 3f, 4f), cw / (SEGMENTS * 2f))
        val barTop = bottom - segH
        val captionLong = localizedContext.getString(R.string.widget_streak_last_7_days)
        val captionShort = localizedContext.getString(R.string.widget_streak_last_7_days_short)
        val caption = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = labelFace
            textSize = t(7f, 9f, 10f)
            letterSpacing = if (WidgetStrings.supportsTracking(captionLong)) .14f else 0f
            fontFeatureSettings = "tnum"
        }
        val showCaption = ch >= 110f
        val captionBaseline = barTop - t(3f, 7f, 9f) - caption.descent()
        val heroGap = t(2.5f, 8f, 12f)
        val heroTop = top + pillH + heroGap
        val heroBottom = (if (showCaption) captionBaseline + caption.ascent() else barTop) - heroGap
        val regionH = (heroBottom - heroTop).coerceAtLeast(1f)

        // ── Hero fitting ───────────────────────────────────────────────────────
        val count = snapshot.count
        val digits = count?.let { numbers.format(it) } ?: "—"
        val plus = count != null && snapshot.lowerBound
        val number = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = heroFace
            fontFeatureSettings = "tnum"
            letterSpacing = if (font == NumberFont.DOT_MATRIX) 0f else -.025f
        }
        val probe = Rect()
        number.textSize = 200f
        number.getTextBounds("0123456789", 0, 10, probe)
        val capRatio = (probe.height() / 200f).takeIf { it > .3f } ?: .72f
        number.getTextBounds(digits, 0, digits.length, probe)
        val digitsLeft200 = probe.left.toFloat()
        val digitsTop200 = probe.top.toFloat()
        val digitsBottom200 = probe.bottom.toFloat()
        val glyphRatio = (probe.height() / 200f).coerceAtLeast(.01f)
        val digitsW200 = probe.width().coerceAtLeast(1).toFloat()
        val plusPaint = TextPaint(number).apply { letterSpacing = 0f; textSize = 200f }
        val plusW200 = if (plus) plusPaint.measureText("+") else 0f
        fun numW(s: Float) = digitsW200 * s / 200f
        fun plusW(s: Float) = if (plus) plusW200 * .42f * s / 200f + s * .03f else 0f

        val unit = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = labelFace
            textSize = t(9f, 11f, 13f)
            color = muted
        }
        var unitText = when (count) {
            null -> ""
            1 -> localizedContext.getString(R.string.widget_streak_unit_one)
            else -> localizedContext.getString(R.string.widget_streak_unit_many)
        }
        if (stacked && count != null) {
            val longForm = localizedContext.getString(
                if (count == 1) R.string.widget_streak_unit_long_one else R.string.widget_streak_unit_long_many,
            )
            if (unit.measureText(longForm) <= cw) unitText = longForm
        }
        if (unitText.isNotEmpty() && unit.measureText(unitText) > cw) {
            unit.textSize *= cw / unit.measureText(unitText)
        }
        var showUnit = !compact && unitText.isNotEmpty()
        val showSpark = active && !compact
        // A placeholder dash stays a quiet glyph instead of being blown up to hero size.
        val maxSize = if (count == null) t(16f, 40f, 56f) else t(34f, 96f, 150f)

        var size: Float
        val flameH: Float
        val numberX: Float
        val baseline: Float
        val flameX: Float
        val flameY: Float
        val unitX: Float
        val unitBaseline: Float
        if (!stacked) {
            val flameK = if (compact) .68f else .5f
            fun col(s: Float): Float {
                val fh = s * capRatio * flameK
                val flameCol = fh * if (showSpark) (FLAME_ASPECT * 1.02f + .17f) else FLAME_ASPECT + .065f
                return maxOf(flameCol, if (showUnit) unit.measureText(unitText) else 0f)
            }
            fun gap(s: Float) = (s * capRatio * .14f).coerceIn(3f, 14f)
            fun total(s: Float) = numW(s) + plusW(s) + gap(s) + col(s)
            size = minOf(regionH / maxOf(glyphRatio, capRatio * flameK * 1.09f), maxSize).coerceAtLeast(.1f)
            repeat(12) {
                val w = total(size)
                if (w <= cw) return@repeat
                size *= (cw / w).coerceIn(.6f, .995f)
            }
            val capH = size * capRatio
            flameH = capH * flameK
            if (showUnit && size * glyphRatio < flameH * 1.09f + unit.descent() - unit.ascent() + 4f) showUnit = false
            val groupLeft = left + (cw - total(size)) / 2f
            numberX = groupLeft - digitsLeft200 * size / 200f
            baseline = heroTop + regionH / 2f - (digitsTop200 + digitsBottom200) * size / 400f
            flameX = groupLeft + numW(size) + plusW(size) + gap(size) + flameH * .0325f
            flameY = baseline + digitsTop200 * size / 200f + if (showSpark) flameH * .09f else 0f
            unitX = flameX - flameH * .0325f
            unitBaseline = baseline
        } else {
            val g1 = 12f
            val g2 = 10f
            flameH = minOf((regionH * .16f).coerceIn(14f, 40f), cw / 1.05f)
            val flameBlock = flameH * if (showSpark) 1.09f else 1.065f
            val capAvail = regionH - flameBlock - g1 - (if (showUnit) g2 + unit.fontMetrics.let { it.descent - it.ascent } else 0f)
            size = minOf(capAvail / glyphRatio, maxSize).coerceAtLeast(.1f)
            repeat(12) {
                val w = numW(size) + plusW(size)
                if (w <= cw) return@repeat
                size *= (cw / w).coerceIn(.6f, .995f)
            }
            val unitBlock = if (showUnit) g2 + unit.descent() - unit.ascent() else 0f
            val groupH = flameBlock + g1 + size * glyphRatio + unitBlock
            val groupTop = heroTop + ((regionH - groupH) / 2f).coerceAtLeast(0f)
            val flameExtent = flameH * if (showSpark) (FLAME_ASPECT * 1.02f + .17f) else FLAME_ASPECT
            flameX = left + (cw - flameExtent) / 2f
            flameY = groupTop + flameH * if (showSpark) .09f else .0325f
            numberX = left + (cw - numW(size) - plusW(size)) / 2f - digitsLeft200 * size / 200f
            baseline = groupTop + flameBlock + g1 - digitsTop200 * size / 200f
            unitX = left + (cw - unit.measureText(unitText)) / 2f
            unitBaseline = baseline + digitsBottom200 * size / 200f + g2 - unit.ascent()
        }
        val capH = size * capRatio
        val flameW = flameH * FLAME_ASPECT

        // ── Card ───────────────────────────────────────────────────────────────
        fun glow(strength: Float) {
            if (!active || strength <= 0f) return
            val clip = canvas.save()
            canvas.clipPath(cardPath)
            paint.style = Paint.Style.FILL
            paint.color = Color.BLACK
            val gx = numberX + digitsLeft200 * size / 200f + numW(size) / 2f
            val gy = baseline + (digitsTop200 + digitsBottom200) * size / 400f
            val outer = maxOf(capH * 2.4f, cw * .5f).coerceAtMost(hypot(width, height) * .75f)
            val boost = if (darkGround) 1f else 1.35f
            paint.shader = RadialGradient(gx, gy, outer,
                intArrayOf(alpha(glowInk, .17f * strength * boost), alpha(glowInk, .06f * strength * boost), alpha(glowInk, 0f)),
                floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(bounds, paint)
            val fx = flameX + flameW / 2f
            val fy = flameY + flameH * .62f
            val inner = flameH * 1.8f
            paint.shader = RadialGradient(fx, fy, inner,
                intArrayOf(alpha(glowInk, .24f * strength * boost), alpha(glowInk, .07f * strength * boost), alpha(glowInk, 0f)),
                floatArrayOf(0f, .4f, 1f), Shader.TileMode.CLAMP)
            canvas.drawCircle(fx, fy, inner, paint)
            paint.shader = null
            canvas.restoreToCount(clip)
        }
        fun sheen(strength: Float) {
            if (strength <= 0f || width < 12f || height < 4f) return
            val inset = radius * .8f
            val peak = (if (darkGround) .22f else .7f) * strength
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1f
            paint.color = Color.BLACK
            paint.shader = LinearGradient(inset, 0f, width - inset, 0f,
                intArrayOf(alpha(Color.WHITE, 0f), alpha(Color.WHITE, peak), alpha(Color.WHITE, 0f)),
                floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP)
            canvas.drawLine(inset, 1f, width - inset, 1f, paint)
            paint.shader = null
            paint.style = Paint.Style.FILL
        }

        if (layer != WidgetRenderer.RenderLayer.FOREGROUND) {
            if (styleRenderer != null && styleTokens != null) {
                styleRenderer.drawCardBackground(canvas, bounds, radius, 1f, design, styleTokens)
                glow(presence)
                styleRenderer.drawCardOverlay(canvas, bounds, radius, 1f, design, styleTokens)
                if (styleTokens.highlightColor == 0) sheen(presence)
            } else if (design.opacity > 0) {
                val material = canvas.saveLayerAlpha(bounds, design.opacity * 255 / 100)
                paint.shader = LinearGradient(0f, 0f, 0f, height,
                    ColorUtils.blendARGB(surface, Color.WHITE, .045f), surface, Shader.TileMode.CLAMP)
                canvas.drawRoundRect(bounds, radius, radius, paint)
                paint.shader = null
                glow(1f)
                if (design.opacity >= 30 && width > 1f && height > 1f) {
                    val edge = ColorUtils.blendARGB(surface, primary, .09f)
                    paint.color = if (active) ColorUtils.blendARGB(edge, glowInk, .22f) else edge
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = hairline
                    val r = (radius - hairline / 2f).coerceAtLeast(0f)
                    canvas.drawRoundRect(RectF(hairline / 2f, hairline / 2f, width - hairline / 2f, height - hairline / 2f), r, r, paint)
                    paint.style = Paint.Style.FILL
                    sheen(1f)
                }
                canvas.restoreToCount(material)
            }
            if (layer == WidgetRenderer.RenderLayer.BACKGROUND) {
                canvas.restoreToCount(save)
                return
            }
        }

        // ── Top row ────────────────────────────────────────────────────────────
        if (showEyebrow) {
            canvas.drawText(eyebrowText, left, centeredBaseline(eyebrow, eyebrowText, rowCenter), eyebrow)
        }
        val pillTint: Int
        val pillEdge: Int
        val pillInkRaw: Int
        when {
            active -> { pillTint = alpha(glowInk, .16f); pillEdge = alpha(glowInk, .38f); pillInkRaw = glowInk }
            pending -> { pillTint = alpha(PENDING_INK, .13f); pillEdge = alpha(PENDING_INK, .32f); pillInkRaw = PENDING_INK }
            else -> { pillTint = alpha(primary, .07f); pillEdge = alpha(primary, .14f); pillInkRaw = muted }
        }
        val pillR = if (sharp) 0f else pillH / 2f
        val pillOpaque = ColorUtils.compositeColors(pillTint, ground)
        val pillInk = readable(pillInkRaw, pillOpaque, 4.5)
        paint.style = Paint.Style.FILL
        paint.color = pillTint
        canvas.drawRoundRect(pillRect, pillR, pillR, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = hairline
        paint.color = pillEdge
        val pillEdgeRect = RectF(pillRect).apply { inset(hairline / 2f, hairline / 2f) }
        val pillEdgeR = (pillR - hairline / 2f).coerceAtLeast(0f)
        canvas.drawRoundRect(pillEdgeRect, pillEdgeR, pillEdgeR, paint)
        paint.style = Paint.Style.FILL
        if (hasDot) {
            val dx = pillRect.left + padX + dotR
            if (active) {
                val dotInk = readable(glowInk, pillOpaque, 3.0)
                paint.color = alpha(dotInk, .28f)
                canvas.drawCircle(dx, rowCenter, dotR * 1.9f, paint)
                paint.color = dotInk
                canvas.drawCircle(dx, rowCenter, dotR, paint)
            } else {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = (dotR * .45f).coerceAtLeast(hairline)
                paint.color = pillInk
                canvas.drawCircle(dx, rowCenter, dotR * .85f, paint)
                paint.style = Paint.Style.FILL
            }
        }
        pillText.color = pillInk
        canvas.drawText(statusLabel, pillRect.left + padX + dotGap, centeredBaseline(pillText, statusLabel, rowCenter), pillText)

        // ── Hero ───────────────────────────────────────────────────────────────
        number.textSize = size
        number.color = if (count == null || count == 0) muted else primary
        if (active && count != null) {
            val lit = ColorUtils.blendARGB(primary, glowInk, .35f)
            if (ColorUtils.calculateContrast(lit, ground) >= 4.5) {
                number.shader = LinearGradient(0f, baseline - capH, 0f, baseline, primary, lit, Shader.TileMode.CLAMP)
            }
        }
        canvas.drawText(digits, numberX, baseline, number)
        number.shader = null
        if (plus) {
            plusPaint.textSize = size * .42f
            plusPaint.color = if (active) accentInk else muted
            plusPaint.getTextBounds("+", 0, 1, probe)
            canvas.drawText("+", numberX + digitsLeft200 * size / 200f + numW(size) + size * .03f - probe.left,
                baseline + digitsTop200 * size / 200f - probe.top, plusPaint)
        }
        drawFlame(canvas, paint, flameX, flameY, flameH, state, glowInk, muted, ground, showSpark)
        if (showUnit) canvas.drawText(unitText, unitX, unitBaseline, unit)

        // ── Momentum bar ───────────────────────────────────────────────────────
        val known = count ?: 0
        val filled = when (state) {
            StreakWidgetPainter.State.ACTIVE -> minOf(known, SEGMENTS)
            StreakWidgetPainter.State.PENDING, StreakWidgetPainter.State.FAILED -> minOf(known, SEGMENTS - 1)
            else -> 0
        }
        if (showCaption) {
            val ratio = if (count == null) "—/${numbers.format(SEGMENTS)}" else "${numbers.format(filled)}/${numbers.format(SEGMENTS)}"
            caption.color = if (active) accentInk else primary
            val ratioW = caption.measureText(ratio)
            canvas.drawText(ratio, right - ratioW, captionBaseline, caption)
            caption.color = muted
            val label = if (cw - ratioW - 8f >= caption.measureText(captionLong)) captionLong else captionShort
            if (caption.measureText(label) <= cw - ratioW - 8f) canvas.drawText(label, left, captionBaseline, caption)
        }
        val segW = (cw - segGap * (SEGMENTS - 1)) / SEGMENTS
        val segR = if (sharp) 0f else segH / 2f
        val seg = RectF()
        for (i in 0 until SEGMENTS) {
            val x = left + i * (segW + segGap)
            seg.set(x, barTop, x + segW, bottom)
            val today = i == SEGMENTS - 1
            val lit = when {
                active -> i >= SEGMENTS - filled
                filled > 0 -> !today && i >= SEGMENTS - 1 - filled
                else -> false
            }
            val ramp = (i + 1f) / SEGMENTS
            paint.style = Paint.Style.FILL
            paint.shader = null
            if (!lit) {
                paint.color = alpha(primary, if (darkGround) .10f else .09f)
                canvas.drawRoundRect(seg, segR, segR, paint)
                if (today && pending) {
                    val ring = readable(PENDING_INK, ground, 3.0)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = (segH * .22f).coerceIn(hairline, 1.25f)
                    paint.color = ring
                    val inset = paint.strokeWidth / 2f
                    val ringRect = RectF(seg).apply { inset(inset, inset) }
                    val rr = (segR - inset).coerceAtLeast(0f)
                    canvas.drawRoundRect(ringRect, rr, rr, paint)
                    paint.style = Paint.Style.FILL
                }
                continue
            }
            if (active) {
                if (today) {
                    // Elliptical halo hugging today's segment.
                    val halo = canvas.save()
                    canvas.clipPath(cardPath)
                    val cx = seg.centerX()
                    val cy = seg.centerY()
                    val r = segW * .7f
                    canvas.scale(1f, (segH * 3.2f / r).coerceAtMost(1f), cx, cy)
                    paint.color = Color.BLACK
                    paint.shader = RadialGradient(cx, cy, r,
                        intArrayOf(alpha(glowInk, .3f * presence), alpha(glowInk, 0f)), null, Shader.TileMode.CLAMP)
                    canvas.drawCircle(cx, cy, r, paint)
                    paint.shader = null
                    canvas.restoreToCount(halo)
                }
                paint.color = Color.BLACK
                paint.shader = LinearGradient(0f, seg.top, 0f, seg.bottom,
                    ColorUtils.blendARGB(glowInk, Color.WHITE, .3f), glowInk, Shader.TileMode.CLAMP)
                paint.alpha = ((.42f + .58f * ramp) * 255).roundToInt()
            } else {
                paint.color = alpha(primary, .38f + .4f * ramp)
            }
            canvas.drawRoundRect(seg, segR, segR, paint)
            paint.shader = null
            paint.alpha = 255
        }
        canvas.restoreToCount(save)
    }

    /** Teardrop flame with a curling inner lick; hot core and 4-point spark while ACTIVE. */
    private fun drawFlame(
        canvas: Canvas, paint: Paint, x: Float, y: Float, h: Float,
        state: StreakWidgetPainter.State, glowInk: Int, muted: Int, ground: Int, spark: Boolean,
    ) {
        if (h < 3f) return
        val w = h * FLAME_ASPECT
        fun px(f: Float) = x + w * f
        fun py(f: Float) = y + h * f
        val outer = Path().apply {
            moveTo(px(.58f), py(0f))
            cubicTo(px(.66f), py(.18f), px(1f), py(.36f), px(1f), py(.64f))
            cubicTo(px(1f), py(.86f), px(.78f), py(1f), px(.5f), py(1f))
            cubicTo(px(.22f), py(1f), px(0f), py(.86f), px(0f), py(.63f))
            cubicTo(px(0f), py(.46f), px(.1f), py(.36f), px(.2f), py(.28f))
            cubicTo(px(.22f), py(.4f), px(.3f), py(.47f), px(.36f), py(.47f))
            cubicTo(px(.36f), py(.26f), px(.46f), py(.1f), px(.58f), py(0f))
            close()
        }
        if (state == StreakWidgetPainter.State.ACTIVE) {
            paint.style = Paint.Style.FILL
            paint.color = Color.BLACK
            paint.shader = LinearGradient(0f, py(0f), 0f, py(1f),
                alpha(glowInk, .55f), glowInk, Shader.TileMode.CLAMP)
            canvas.drawPath(outer, paint)
            paint.shader = null
            val core = Path().apply {
                moveTo(px(.53f), py(.5f))
                cubicTo(px(.6f), py(.62f), px(.76f), py(.7f), px(.76f), py(.8f))
                cubicTo(px(.76f), py(.88f), px(.64f), py(.91f), px(.5f), py(.91f))
                cubicTo(px(.36f), py(.91f), px(.26f), py(.86f), px(.26f), py(.78f))
                cubicTo(px(.26f), py(.68f), px(.4f), py(.62f), px(.53f), py(.5f))
                close()
            }
            paint.color = ColorUtils.blendARGB(glowInk, Color.WHITE, .62f)
            canvas.drawPath(core, paint)
            if (spark) {
                val cx = px(1.02f)
                val cy = py(.08f)
                val r = h * .17f
                val star = Path().apply {
                    moveTo(cx, cy - r)
                    quadTo(cx, cy, cx + r, cy)
                    quadTo(cx, cy, cx, cy + r)
                    quadTo(cx, cy, cx - r, cy)
                    quadTo(cx, cy, cx, cy - r)
                    close()
                }
                paint.color = ColorUtils.blendARGB(glowInk, Color.WHITE, .35f)
                canvas.drawPath(star, paint)
            }
        } else {
            val live = state == StreakWidgetPainter.State.PENDING || state == StreakWidgetPainter.State.FAILED
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = (h * .065f).coerceIn(1f, 3f)
            paint.strokeJoin = Paint.Join.ROUND
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = alpha(readable(muted, ground, 3.0), if (live) .9f else .5f)
            canvas.drawPath(outer, paint)
            paint.style = Paint.Style.FILL
        }
    }

    private fun centeredBaseline(paint: Paint, text: String, centerY: Float): Float {
        val bounds = Rect()
        paint.getTextBounds(text, 0, text.length, bounds)
        return centerY - bounds.exactCenterY()
    }

    private fun alpha(color: Int, fraction: Float): Int =
        ColorUtils.setAlphaComponent(color, (Color.alpha(color) * fraction.coerceIn(0f, 1f)).roundToInt())

    /** Nudges [color] toward black/white until it meets [min] contrast on the opaque [ground]. */
    private fun readable(color: Int, ground: Int, min: Double): Int {
        val opaque = ColorUtils.setAlphaComponent(color, 255)
        if (ColorUtils.calculateContrast(opaque, ground) >= min) return opaque
        val target = if (ColorUtils.calculateLuminance(ground) > .4) Color.BLACK else Color.WHITE
        for (step in 1..10) {
            val candidate = ColorUtils.blendARGB(opaque, target, step / 10f)
            if (ColorUtils.calculateContrast(candidate, ground) >= min) return candidate
        }
        return target
    }
}
