package com.example.githubwidget.widget

import android.content.Context
import android.graphics.*
import android.text.TextPaint
import com.example.githubwidget.R
import com.example.githubwidget.data.*
import com.example.githubwidget.design.*
import java.text.NumberFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.min

/** Shared by the launcher and the live editor; no network access while drawing. */
internal object FocusWidgetPainter {
    data class Activity(val streak: Int, val today: Int, val week: Int)

    fun activity(data: UserData, today: LocalDate = LocalDate.now()): Activity {
        val counts = data.contributions.days.associate { it.date to it.count }
        var day = if ((counts[today] ?: 0) > 0) today else today.minusDays(1)
        var streak = 0
        while ((counts[day] ?: 0) > 0) { streak++; day = day.minusDays(1) }
        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
        return Activity(streak, counts[today] ?: 0,
            counts.filterKeys { !it.isBefore(monday) && !it.isAfter(today) }.values.sum())
    }

    fun profileLinks(design: WidgetDesign, data: UserData): List<ProfileLink> = buildList {
        if (design.profileShowGitHub) add(ProfileLink("github.com/${data.contributions.username}", "https://github.com/${data.contributions.username}"))
        if (design.profileShowWebsite) GitHubApi.webUrl(data.profile?.website)?.let {
            add(ProfileLink(it.removePrefix("https://").removePrefix("http://").trimEnd('/'), it))
        }
        if (design.profileShowSocials) data.profile?.socialLinks.orEmpty().forEach { link ->
            GitHubApi.webUrl(link.url)?.let { url ->
                add(ProfileLink(url.removePrefix("https://").removePrefix("http://").trimEnd('/'), url))
            }
        }
    }.distinctBy { it.url }.filterNot { it.url in design.profileHiddenLinks }

    const val PROFILE_LINK_SIZE = 48f
    const val PROFILE_FOOTER_OFFSET = 10f

    data class DockItem(val label: String, val url: String?)

    /** Coordinates use the renderer's content rectangle; each link gets at least 48dp. */
    fun profileDock(
        contentWidth: Float,
        contentHeight: Float,
        design: WidgetDesign,
        data: UserData,
        context: Context? = null,
    ): List<DockItem> {
        if (contentHeight < 120f || contentWidth < PROFILE_LINK_SIZE) return emptyList()
        val links = profileLinks(design, data)
        val capacity = (contentWidth / PROFILE_LINK_SIZE).toInt().coerceIn(1, 6)
        val allConnections = context?.let { AppLocale.wrap(it).getString(R.string.widget_profile_all_connections) }
            ?: "All connections"
        return if (links.size <= capacity) links.map { DockItem(it.label, it.url) }
        else links.take(capacity - 1).map { DockItem(it.label, it.url) } + DockItem(allConnections, null)
    }

    private fun compactCount(value: Int, locale: Locale = Locale.getDefault()): String = when {
        value >= 1_000_000 -> String.format(locale, "%.1fM", value / 1_000_000f)
        value >= 10_000 -> String.format(locale, "%.1fk", value / 1_000f)
        else -> NumberFormat.getIntegerInstance(locale).format(value)
    }

    private data class ProfileMetric(val value: Int?, val label: String, val spoken: String)

    private fun profileMetrics(design: WidgetDesign, data: UserData, context: Context? = null): List<ProfileMetric> = buildList {
        val localized = context?.let { AppLocale.wrap(it) }
        val locale = localized?.let { AppLocale.activeLocale(it) } ?: Locale.getDefault()
        val nf = NumberFormat.getIntegerInstance(locale)
        val unavailable = localized?.getString(R.string.widget_value_unavailable) ?: "Unavailable"
        fun formatted(value: Int?) = value?.let(nf::format) ?: unavailable
        fun addMetric(
            count: ProfileCount,
            enabled: Boolean,
            value: Int?,
            labelRes: Int,
            spokenRes: Int,
            fallbackSpoken: String,
        ) {
            if (design.profileStreakReplaces == count) {
                val streak = activity(data).streak
                val label = localized?.getString(R.string.widget_profile_metric_streak) ?: "Streak"
                val spoken = localized?.getString(
                    if (streak == 1) R.string.widget_profile_cd_streak_one else R.string.widget_profile_cd_streak_many,
                    nf.format(streak),
                ) ?: "$streak ${if (streak == 1) "day contribution streak" else "days contribution streak"}"
                add(ProfileMetric(streak, label, spoken))
            } else if (enabled) {
                val label = localized?.getString(labelRes) ?: count.label
                val spoken = localized?.getString(spokenRes, formatted(value))
                    ?: "${value ?: "Unavailable"} $fallbackSpoken"
                add(ProfileMetric(value, label, spoken))
            }
        }
        addMetric(ProfileCount.FOLLOWERS, design.profileShowFollowers, data.profile?.followers,
            R.string.widget_profile_metric_followers, R.string.widget_profile_cd_followers, "followers")
        addMetric(ProfileCount.FOLLOWING, design.profileShowFollowing, data.profile?.following,
            R.string.widget_profile_metric_following, R.string.widget_profile_cd_following, "following")
        addMetric(ProfileCount.REPOS, design.profileShowRepos, data.profile?.publicRepos,
            R.string.widget_profile_metric_repos, R.string.widget_profile_cd_repos, "public repositories")
    }

    fun accessibilityText(design: WidgetDesign, data: UserData, today: LocalDate = LocalDate.now(ZoneOffset.UTC)): String {
        val username = data.contributions.username
        return when {
            design.layout == WidgetLayout.STREAK -> StreakWidgetPainter.snapshot(data, WidgetRenderer.Placeholder.NONE).description()
            design.layout.isWeeklyGoal -> "$username: ${activity(data).week} of ${design.weeklyGoal} contributions this week."
            design.layout == WidgetLayout.PROFILE -> buildList {
                if (design.profileShowName) data.profile?.displayName?.let { add(it) }
                if (design.profileShowHandle) add("@$username")
                profileMetrics(design, data).forEach { add(it.spoken) }
                addAll(profileLinks(design, data).map { it.label })
            }.joinToString(". ")
            else -> "GitHub contributions for $username: ${data.contributions.calendarYearTotal(today)} this year"
        } + ". " + WidgetRenderer.updatedAgo(data.fetchedAt)
    }

    fun accessibilityText(
        context: Context,
        design: WidgetDesign,
        data: UserData,
        today: LocalDate = LocalDate.now(ZoneOffset.UTC),
    ): String {
        val localized = AppLocale.wrap(context)
        val locale = AppLocale.activeLocale(localized)
        val nf = NumberFormat.getIntegerInstance(locale)
        val username = data.contributions.username
        val summary = when {
            design.layout == WidgetLayout.STREAK ->
                StreakWidgetPainter.snapshot(data, WidgetRenderer.Placeholder.NONE, today).description(localized)
            design.layout.isWeeklyGoal -> localized.getString(
                R.string.widget_goal_cd,
                username,
                nf.format(activity(data).week),
                nf.format(design.weeklyGoal),
            )
            design.layout == WidgetLayout.PROFILE -> buildList {
                if (design.profileShowName) data.profile?.displayName?.let { add(it) }
                if (design.profileShowHandle) add("@$username")
                profileMetrics(design, data, localized).forEach { add(it.spoken) }
                addAll(profileLinks(design, data).map { it.label })
            }.joinToString(". ")
            else -> localized.getString(
                R.string.widget_contributions_cd,
                username,
                nf.format(data.contributions.calendarYearTotal(today)),
            )
        }
        return "$summary. ${WidgetRenderer.updatedAgo(localized, data.fetchedAt)}"
    }

    fun draw(canvas: Canvas, area: RectF, scale: Float, design: WidgetDesign, colors: ColorSet,
             context: Context, font: NumberFont, data: UserData, avatar: Bitmap?,
             contentWidthDp: Float, contentHeightDp: Float, weeklyGoalPreviewDate: LocalDate? = null) {
        val localized = AppLocale.wrap(context)
        val state = canvas.save()
        if (design.layout == WidgetLayout.PROFILE) {
            canvas.clipRect(area.left, scale, canvas.width - scale, area.bottom + PROFILE_FOOTER_OFFSET * scale)
        } else {
            canvas.clipRect(area)
        }
        Card(canvas, area, scale, design, colors, localized, font, data, avatar, contentWidthDp, contentHeightDp)
            .draw(weeklyGoalPreviewDate)
        canvas.restoreToCount(state)
    }

    private class Card(val c: Canvas, val r: RectF, val s: Float, val d: WidgetDesign,
                       val colors: ColorSet, val context: Context, val font: NumberFont,
                       val data: UserData, val avatar: Bitmap?, val contentWidthDp: Float,
                       val contentHeightDp: Float) {
        fun dp(v: Float) = v * s
        val locale = AppLocale.activeLocale(context)
        val nf = NumberFormat.getIntegerInstance(locale)
        fun paint(size: Float, color: Int = colors.textPrimary, numeric: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = dp(size)
            this.color = color
            typeface = NumberFont.typeface(context, if (numeric) font else if (font == NumberFont.DOT_MATRIX) NumberFont.SYSTEM else font, if (numeric) 700 else 500)
            if (d.opacity < 45) setShadowLayer(dp(3f), 0f, dp(1f), if (colors.isDark) 0x99000000.toInt() else 0x66FFFFFF)
        }
        fun line(value: String, x: Float, y: Float, width: Float, size: Float = 12f,
                 color: Int = colors.textPrimary, numeric: Boolean = false, center: Boolean = false) {
            if (width <= 0 || y > r.bottom) return
            val p = paint(size, color, numeric)
            if (numeric) {
                val measured = p.measureText(value)
                if (measured > width) p.textSize = (p.textSize * width / measured).coerceAtLeast(dp(7f))
            }
            val shown = WidgetRenderer.ellipsize(value, p, width)
            val actualX = if (center) x + (width - p.measureText(shown)) / 2 else x
            c.drawText(shown, actualX, y, p)
        }
        fun draw(weeklyGoalPreviewDate: LocalDate?) = when (d.layout) {
            WidgetLayout.PROFILE -> profile()
            else -> goal(weeklyGoalPreviewDate)
        }
        private fun goal(weeklyGoalPreviewDate: LocalDate?) {
            val today = weeklyGoalPreviewDate ?: LocalDate.now()
            val dayIndex = today.dayOfWeek.value - 1
            val monday = today.minusDays(dayIndex.toLong())
            val byDate = data.contributions.days.associate { it.date to it.count }
            val days = (0..dayIndex).map { byDate[monday.plusDays(it.toLong())] ?: 0 }
            val total = days.sum()
            val target = d.weeklyGoal.coerceAtLeast(1)
            val progress = (total.toFloat() / target).coerceIn(0f, 1f)
            val percent = "${nf.format((total.toLong() * 100 / target).coerceAtMost(100))}%"
            val count = nf.format(total)
            val targetLabel = nf.format(target)
            val wide = r.width() >= dp(210f) && r.width() >= r.height() * 1.35f
            val headerCenter = r.top + dp(8.5f)
            val badge = if (total >= target) context.getString(R.string.widget_goal_badge_met) else percent
            val badgePaint = paint(9f, colors.textPrimary, numeric = true)
            val maxBadgeWidth = r.width() * .48f
            var badgeWidth = badgePaint.measureText(badge) + dp(14f)
            if (badgeWidth > maxBadgeWidth && maxBadgeWidth > dp(16f)) {
                val targetTextW = (maxBadgeWidth - dp(12f)).coerceAtLeast(dp(1f))
                val measured = badgePaint.measureText(badge).coerceAtLeast(1f)
                badgePaint.textSize = (badgePaint.textSize * targetTextW / measured).coerceAtLeast(dp(6.5f))
                badgeWidth = minOf(maxBadgeWidth, badgePaint.measureText(badge) + dp(12f))
            }
            val badgeLeft = r.right - badgeWidth
            if (badgeLeft > r.left) {
                chip(RectF(badgeLeft, r.top, r.right, r.top + dp(17f)), 9f, accented = true)
                val shownBadge = WidgetRenderer.ellipsize(badge, badgePaint, (badgeWidth - dp(10f)).coerceAtLeast(0f))
                val badgeTextX = badgeLeft + (badgeWidth - badgePaint.measureText(shownBadge)) / 2f
                c.drawText(shownBadge, badgeTextX, badgePaint.centerBaseline(headerCenter), badgePaint)
            }
            val title = paint(10f, colors.textSecondary, numeric = true)
            val header = title.centerBaseline(headerCenter)
            val titleText = context.getString(R.string.widget_goal_header)
            val useTracking = WidgetStrings.supportsTracking(titleText)
            title.letterSpacing = if (useTracking) .11f else 0f
            val titleWidth = badgeLeft - r.left - dp(5f)
            var titleDrawnWidth = 0f
            if (titleWidth > 0f) {
                if (useTracking && title.measureText(titleText) > titleWidth) {
                    title.letterSpacing = 0f
                }
                val shownTitle = WidgetRenderer.ellipsize(titleText, title, titleWidth)
                c.drawText(shownTitle, r.left, header, title)
                titleDrawnWidth = title.measureText(shownTitle)
            }
            val dateLabel = if (weeklyGoalPreviewDate != null) {
                context.getString(R.string.widget_goal_example_week)
            } else {
                WidgetStrings.formatWeekRange(monday, locale)
            }
            val datePaint = paint(10f, colors.textSecondary)
            val dateLeft = badgeLeft - dp(9f) - datePaint.measureText(dateLabel)
            if (r.width() >= dp(210f) && dateLeft >= r.left + titleDrawnWidth + dp(8f)) {
                c.drawText(dateLabel, dateLeft, datePaint.centerBaseline(headerCenter), datePaint)
            }
            if (r.height() < dp(62f)) {
                goalReading(RectF(r.left, r.top + dp(19f), r.right, r.bottom), count, targetLabel)
                return
            }
            val body = RectF(r.left, r.top + dp(20f), r.right, r.bottom - dp(17f))
            val visual = RectF(body)
            if (d.layout != WidgetLayout.WEEKLY_GOAL_METER && (wide || d.layout != WidgetLayout.WEEKLY_GOAL)) {
                val reading = RectF(body)
                if (wide) {
                    reading.right = body.centerX() - dp(4f)
                    visual.left = reading.right + dp(8f)
                } else {
                    reading.bottom = body.top + body.height() * .39f
                    visual.top = reading.bottom + dp(2f)
                }
                goalReading(reading, count, targetLabel)
            }
            when (d.layout) {
                WidgetLayout.WEEKLY_GOAL_METER -> goalMeter(body, count, targetLabel, progress, wide)
                WidgetLayout.WEEKLY_GOAL_WEEK -> goalWeek(visual, days, target)
                WidgetLayout.WEEKLY_GOAL_ASCENT -> goalAscent(visual, progress)
                else -> goalArc(
                    visual, progress, if (wide) percent else count,
                    if (wide) context.getString(R.string.widget_goal_of_goal)
                    else context.getString(R.string.widget_goal_of_target, targetLabel),
                )
            }
            val footerBaseline = paint(10f).centerBaseline(r.bottom - dp(7f))
            val remaining = 6 - dayIndex
            val status = if (total >= target) context.getString(R.string.widget_goal_met)
                else context.getString(R.string.widget_goal_to_go, nf.format(target - total))
            line(status, r.left, footerBaseline, if (r.width() >= dp(106f)) r.width() * .56f else r.width(), 10f,
                if (total >= target) colors.textPrimary else colors.textSecondary)
            if (r.width() >= dp(106f)) {
                val caption = when (remaining) {
                    0 -> context.getString(R.string.widget_goal_ends_today)
                    1 -> context.getString(R.string.widget_goal_day_left_one)
                    else -> context.getString(R.string.widget_goal_days_left_many, nf.format(remaining))
                }
                goalEnd(caption, r.right, footerBaseline, colors.textSecondary, r.width() * .44f)
            }
        }

        private fun Paint.lineHeight() = descent() - ascent()
        private fun Paint.centerBaseline(y: Float) = y - (ascent() + descent()) / 2

        private fun goalEnd(value: String, right: Float, baseline: Float, color: Int, width: Float) {
            val p = paint(10f, color)
            val shown = WidgetRenderer.ellipsize(value, p, width)
            c.drawText(shown, right - p.measureText(shown), baseline, p)
        }

        private fun goalReading(area: RectF, count: String, target: String) {
            if (area.isEmpty) return
            val size = (area.height() / s * .47f).coerceIn(14f, 38f)
            val valuePaint = paint(size, colors.textPrimary, numeric = true)
            val targetPaint = paint(size * .53f, colors.textSecondary)
            val suffix = "/ $target"
            val gap = min(dp(5f), area.width() * .05f)
            val caption = paint(10f, colors.textSecondary)
            val captionHeight = if (area.height() >= dp(43f)) caption.lineHeight() + dp(2f) else 0f
            val scale = minOf(1f, (area.width() - gap) /
                (valuePaint.measureText(count) + targetPaint.measureText(suffix)),
                (area.height() - captionHeight) / maxOf(valuePaint.lineHeight(), targetPaint.lineHeight()))
            valuePaint.textSize *= scale
            targetPaint.textSize *= scale
            val ascent = min(valuePaint.ascent(), targetPaint.ascent())
            val descent = maxOf(valuePaint.descent(), targetPaint.descent())
            val baseline = area.centerY() - (ascent + descent + captionHeight) / 2
            val countWidth = valuePaint.measureText(count)
            val left = area.centerX() - (countWidth + gap + targetPaint.measureText(suffix)) / 2
            c.drawText(count, left, baseline, valuePaint)
            c.drawText(suffix, left + countWidth + gap, baseline, targetPaint)
            if (captionHeight > 0f) line(context.getString(R.string.widget_goal_contributions), area.left,
                baseline + descent + dp(2f) - caption.ascent(), area.width(), 10f, colors.textSecondary, center = true)
        }

        private fun tint(color: Int, alpha: Int) = (color and 0x00FFFFFF) or (alpha shl 24)

        private fun gradient(top: Float, bottom: Float, start: Int, end: Int) =
            LinearGradient(0f, top, 0f, bottom, start, end, Shader.TileMode.CLAMP)

        private fun chip(rect: RectF, radius: Float, accented: Boolean = false) {
            if (rect.width() <= 0f || rect.height() <= 0f) return
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = tint(if (accented) colors.accent else colors.textPrimary, if (accented) 30 else 15)
            }
            c.drawRoundRect(rect, dp(radius), dp(radius), p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = dp(.75f)
            p.color = tint(if (accented) colors.accent else colors.textSecondary, if (accented) 115 else 65)
            val outline = RectF(rect).apply { inset(p.strokeWidth / 2, p.strokeWidth / 2) }
            c.drawRoundRect(outline, dp(radius), dp(radius), p)
        }

        private fun goalArc(area: RectF, progress: Float, amount: String, label: String) {
            // The 270-degree sweep ends at 45 degrees below the horizontal.
            val lowerExtent = .70710677f
            val diameter = min(area.width() - dp(14f), (area.height() - dp(14f)) * 2 / (1 + lowerExtent))
            if (diameter <= dp(8f)) return
            val radius = diameter / 2
            val cy = area.centerY() + radius * (1 - lowerExtent) / 2
            val ring = RectF(area.centerX() - radius, cy - radius, area.centerX() + radius, cy + radius)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                color = colors.levels[0]
            }
            val stroke = min(dp(8f), diameter * .14f)
            p.strokeWidth = stroke
            c.drawArc(ring, 135f, 270f, false, p)
            if (progress > 0f) {
                val sweep = 270f * progress
                p.color = tint(colors.accent, 39)
                p.strokeWidth = stroke + dp(6f)
                c.drawArc(ring, 135f, sweep, false, p)
                p.strokeWidth = stroke
                p.color = Color.WHITE
                p.shader = gradient(ring.top, ring.bottom, colors.accent, tint(colors.accent, 155))
                c.drawArc(ring, 135f, sweep, false, p)
                p.shader = null
                p.style = Paint.Style.FILL
                p.color = colors.textPrimary
                val angle = Math.toRadians((135f + sweep).toDouble())
                c.drawCircle(
                    ring.centerX() + diameter / 2 * kotlin.math.cos(angle).toFloat(),
                    ring.centerY() + diameter / 2 * kotlin.math.sin(angle).toFloat(),
                    stroke * .28f, p
                )
            }
            val size = (diameter / s * .28f).coerceIn(8f, 32f)
            val hasLabel = diameter >= dp(49f)
            val width = (diameter - stroke) * .70f
            val number = paint(size, colors.textPrimary, numeric = true)
            number.textSize *= minOf(1f, width / number.measureText(amount))
            val caption = paint(9f, colors.textSecondary)
            val captionHeight = if (hasLabel) caption.lineHeight() else 0f
            val baseline = number.centerBaseline(ring.centerY() - captionHeight / 2)
            c.drawText(amount, ring.centerX() - number.measureText(amount) / 2, baseline, number)
            if (hasLabel) line(label, ring.centerX() - width / 2, baseline + number.descent() - caption.ascent(),
                width, 9f, colors.textSecondary, center = true)
        }

        private fun goalMeter(area: RectF, count: String, target: String, progress: Float, wide: Boolean) {
            val caption = area.height() >= dp(50f)
            val axisPaint = paint(10f)
            val bottom = area.bottom - if (caption) axisPaint.lineHeight() + dp(2f) else dp(2f)
            val barHeight = min(dp(15f), area.height() * .22f)
            val barTop = bottom - barHeight
            goalReading(RectF(area.left, area.top, area.right, barTop - dp(3f)), count, target)
            val blocks = if (wide) 16 else 10
            val gap = dp(3f)
            val width = (area.width() - gap * (blocks - 1)) / blocks
            if (width <= 0f) return
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            val radius = min(width, barHeight) / 2f
            val track = gradient(barTop, bottom, colors.border, colors.levels[0])
            val lit = gradient(barTop, bottom, colors.accent, tint(colors.accent, 175))
            repeat(blocks) { index ->
                val left = area.left + index * (width + gap)
                val right = left + width
                p.shader = track
                c.drawRoundRect(left, barTop, right, bottom, radius, radius, p)
                val fill = (progress * blocks - index).coerceIn(0f, 1f)
                if (fill > 0f) {
                    val clip = c.save()
                    c.clipRect(left, barTop, left + width * fill, bottom)
                    p.shader = lit
                    c.drawRoundRect(left, barTop, right, bottom, radius, radius, p)
                    c.restoreToCount(clip)
                }
            }
            if (caption) {
                line(nf.format(0), area.left, area.bottom - axisPaint.descent(), area.width() / 4, 10f, colors.textSecondary)
                goalEnd(target, area.right, area.bottom - axisPaint.descent(), colors.textSecondary, area.width() * .5f)
            }
        }

        private fun goalWeek(area: RectF, days: List<Int>, target: Int) {
            val column = area.width() / 7
            val captionSize = if (column >= dp(22f)) 10f else 8f
            val showCounts = area.height() >= dp(40f)
            val axisPaint = paint(captionSize)
            val labelBand = axisPaint.lineHeight() + dp(2f)
            val barTop = area.top + if (showCounts) labelBand else dp(1f)
            val showDays = area.height() >= labelBand + dp(6f)
            val barBottom = area.bottom - if (showDays) labelBand else dp(1f)
            val barHeight = barBottom - barTop
            if (barHeight < dp(5f)) return
            val dailyTarget = target / 7f
            val peak = maxOf((days.maxOrNull() ?: 0).toFloat(), dailyTarget * 1.15f, 1f)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            repeat(7) { index ->
                val x = area.left + index * column
                val half = min(column * .28f, dp(9f))
                val center = x + column / 2
                val count = days.getOrNull(index)
                val textColor = if (index == days.lastIndex) colors.accent else colors.textSecondary
                if (showCounts) {
                    line(count?.let(nf::format) ?: "–", x, area.top - axisPaint.ascent(),
                        column, captionSize, textColor, center = true)
                }
                val radius = half
                p.shader = null
                p.color = colors.levels[0]
                c.drawRoundRect(center - half, barTop, center + half, barBottom, radius, radius, p)
                if (count != null && count > 0) {
                    val top = barBottom - (barHeight * count / peak).coerceAtLeast(dp(1f))
                    val isToday = index == days.lastIndex
                    p.shader = gradient(top, barBottom,
                        tint(colors.accent, if (isToday) 255 else 170),
                        tint(colors.accent, if (isToday) 160 else 95))
                    c.drawRoundRect(center - half, top, center + half, barBottom, radius, radius, p)
                }
                if (index == days.lastIndex) {
                    p.shader = null
                    p.color = tint(colors.accent, 155)
                    p.style = Paint.Style.STROKE
                    p.strokeWidth = dp(.75f)
                    c.drawRoundRect(center - half, barTop, center + half, barBottom, radius, radius, p)
                    p.style = Paint.Style.FILL
                }
                val dayOfWeek = DayOfWeek.of(index + 1)
                val shortDay = dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
                val narrowDay = dayOfWeek.getDisplayName(TextStyle.NARROW, locale)
                val label = if (column >= dp(22f) && axisPaint.measureText(shortDay) <= column) shortDay else narrowDay
                if (showDays) line(label, x, area.bottom - axisPaint.descent(), column, captionSize, textColor, center = true)
            }
            val guide = barBottom - barHeight * dailyTarget / peak
            p.shader = null
            p.color = tint(colors.textSecondary, 140)
            p.strokeWidth = dp(.8f)
            p.pathEffect = DashPathEffect(floatArrayOf(dp(3f), dp(3f)), 0f)
            c.drawLine(area.left, guide, area.right, guide, p)
        }

        private fun goalAscent(area: RectF, progress: Float) {
            if (area.isEmpty) return
            val markerRadius = minOf(dp(5f), area.height() / 4, area.width() / 4)
            val left = area.left + markerRadius
            val right = area.right - markerRadius
            val bottom = area.bottom - markerRadius
            val top = area.top + markerRadius
            val stepWidth = (right - left) / 4
            val stepHeight = (bottom - top) / 4
            fun climb(position: Float): Path = Path().apply {
                moveTo(left, bottom)
                repeat(4) { step ->
                    val fraction = (position - step).coerceIn(0f, 1f)
                    if (fraction > 0f) {
                        val x = left + stepWidth * step
                        val y = bottom - stepHeight * step
                        lineTo(x + stepWidth * min(fraction, .65f), y)
                        if (fraction > .65f) {
                            lineTo(x + stepWidth * fraction, y - stepHeight * (fraction - .65f) / .35f)
                        }
                    }
                }
            }
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = tint(colors.textSecondary, 46)
                strokeWidth = dp(.8f)
            }
            for (y in listOf(bottom, (bottom + top) / 2, top)) c.drawLine(left, y, right, y, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = dp(2f)
            p.strokeJoin = Paint.Join.ROUND
            p.strokeCap = Paint.Cap.ROUND
            p.color = colors.border
            c.drawPath(climb(4f), p)

            val x = left + (right - left) * progress
            val position = progress * 4
            val step = position.toInt()
            val rise = ((position - step - .65f) / .35f).coerceAtLeast(0f)
            val y = bottom - stepHeight * (step + rise)
            val route = climb(position)
            if (progress > 0f) {
                p.style = Paint.Style.FILL
                p.shader = gradient(top, bottom, tint(colors.accent, 105), tint(colors.accent, 8))
                c.drawPath(Path(route).apply { lineTo(x, bottom); close() }, p)
                p.shader = null
                p.style = Paint.Style.STROKE
                p.strokeWidth = dp(6f)
                p.color = tint(colors.accent, 42)
                c.drawPath(route, p)
                p.strokeWidth = dp(2.2f)
                p.color = colors.accent
                c.drawPath(route, p)
            }
            p.style = Paint.Style.FILL
            p.color = tint(colors.accent, 55)
            c.drawCircle(x, y, markerRadius, p)
            p.color = colors.accent
            c.drawCircle(x, y, markerRadius * .64f, p)
            p.color = colors.textPrimary
            c.drawCircle(x, y, markerRadius * .27f, p)
        }

        fun profile() {
            val name = data.profile?.displayName ?: data.contributions.username
            val login = "@${data.contributions.username}"
            val dock = profileDock(contentWidthDp, contentHeightDp, d, data, context)
            val footerTop = if (dock.isEmpty()) r.bottom else r.bottom - dp(PROFILE_LINK_SIZE - PROFILE_FOOTER_OFFSET)
            val wide = contentWidthDp >= 220f && contentHeightDp >= 125f
            val tall = r.height() > r.width() * 1.1f && r.height() >= dp(210f)
            val metrics = profileMetrics(d, data, context)

            fun profileText(text: String, x: Float, y: Float, width: Float, size: Float,
                            typeface: Typeface, color: Int = colors.textSecondary, minSize: Float = size) {
                if (width <= 0f || y > r.bottom) return
                val p = paint(size, color).apply { this.typeface = typeface }
                val measured = p.measureText(text)
                if (measured > width && minSize < size) {
                    p.textSize = (p.textSize * width / measured).coerceAtLeast(dp(minSize))
                }
                c.drawText(WidgetRenderer.ellipsize(text, p, width), x, y, p)
            }

            fun identity(text: String, x: Float, y: Float, width: Float, size: Float, bold: Boolean = false) {
                val style = if (bold) Typeface.BOLD else Typeface.NORMAL
                val face = when (d.profileTypeface) {
                    ProfileTypeface.MONO -> Typeface.create(Typeface.MONOSPACE, style)
                    ProfileTypeface.SANS -> NumberFont.typeface(context, NumberFont.INTER, if (bold) 700 else 400)
                    ProfileTypeface.CONDENSED -> Typeface.create("sans-serif-condensed", style)
                }
                profileText(text, x, y, width, size, face, if (bold) colors.textPrimary else colors.textSecondary,
                    minSize = if (bold) size * .8f else size)
            }

            val countFace = if (font == NumberFont.SYSTEM) Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                else NumberFont.typeface(context, font, 700)

            fun stats(x: Float, top: Float, width: Float, size: Float) {
                if (metrics.isEmpty() || top + dp(34f) > footerTop) return
                val column = width / metrics.size
                val gap = min(dp(5f), column * .10f)
                val padding = min(dp(7f), column * .12f)
                metrics.forEachIndexed { i, (value, label) ->
                    val left = x + column * i
                    val right = left + column - if (i == metrics.lastIndex) 0f else gap
                    val textWidth = right - left - 2 * padding
                    chip(RectF(left, top, right, top + dp(34f)), 7f)
                    profileText(value?.let { compactCount(it, locale) } ?: "—", left + padding, top + dp(17f),
                        textWidth, size.coerceAtMost(18f), countFace, colors.textPrimary, minSize = 10f)
                    profileText(label, left + padding, top + dp(29f), textWidth,
                        if (column >= dp(55f)) 10f else 9f, Typeface.DEFAULT, minSize = 8f)
                }
            }

            val bodyHeight = footerTop - r.top
            val identityLines = listOf(d.profileShowName, d.profileShowHandle).count { it }
            val hasMetrics = metrics.isNotEmpty()

            fun identityBlock(x: Float, top: Float, width: Float, size: Float, compact: Boolean = false) {
                if (d.profileShowName) identity(name, x, top + dp(size), width, size, bold = true)
                if (d.profileShowHandle && width > dp(2f)) {
                    val handleSize = if (compact) 9f else 11f
                    val pillTop = top + dp(if (d.profileShowName) size + 3f else 0f)
                    val padding = min(dp(6f), width * .12f)
                    val pillWidth = min(width, paint(handleSize).measureText(login) + 2 * padding + dp(3f))
                    chip(RectF(x, pillTop, x + pillWidth, pillTop + dp(handleSize + 4f)), 8f)
                    identity(login, x + padding, pillTop + dp(handleSize + 1f),
                        pillWidth - 2 * padding, handleSize)
                }
            }

            if (wide || tall) {
                val left = r.right - r.width() * if (wide) .68f else .56f
                val right = c.width - dp(1f)
                val top = dp(1f)
                val bottom = if (wide) c.height - dp(9f) else min(footerTop, top + (right - left) * 1.65f)
                val texture = RectF(left, top, right, bottom)
                ProfileTexture.drawContours(c, texture, colors.textSecondary, colors.isDark, s)
            }

            when {
                tall -> {
                    val rowHeight = (bodyHeight / 9f).coerceIn(dp(24f), dp(38f))
                    val metricsHeight = rowHeight * metrics.size
                    val identityHeight = dp(when {
                        identityLines == 2 -> 46f
                        identityLines == 1 -> 29f
                        else -> 0f
                    })
                    val photoGap = if (identityLines > 0 || hasMetrics) dp(10f) else 0f
                    val photo = if (d.profileShowAvatar) {
                        minOf(r.width(), bodyHeight - metricsHeight - identityHeight - photoGap).coerceAtLeast(0f)
                    } else 0f
                    val blockHeight = photo + (if (photo > 0f) photoGap else 0f) + identityHeight + metricsHeight
                    var y = r.top + (bodyHeight - blockHeight).coerceAtLeast(0f) / 2f
                    if (photo > 0f) {
                        avatar(r.centerX() - photo / 2f, y, photo)
                        y += photo + photoGap
                    }
                    identityBlock(r.left, y, r.width(), 21f)
                    y += identityHeight
                    metrics.forEachIndexed { i, (value, label) ->
                        val top = y + rowHeight * i
                        val baseline = top + rowHeight / 2f + dp(3f)
                        val split = r.width() * .55f
                        val count = value?.let { compactCount(it, locale) } ?: "—"
                        val countPaint = paint(18f, colors.textPrimary).apply { typeface = countFace }
                        val padding = dp(8f)
                        val countWidth = r.width() - split - padding
                        val shown = WidgetRenderer.ellipsize(count, countPaint, countWidth)
                        chip(RectF(r.left, top, r.right, top + rowHeight - dp(4f)), 7f)
                        profileText(label, r.left + padding, baseline, split - padding - dp(4f), 11f, Typeface.DEFAULT, minSize = 9f)
                        c.drawText(shown, r.right - padding - countPaint.measureText(shown), baseline, countPaint)
                    }
                }
                wide -> {
                    val separateStats = hasMetrics && bodyHeight >= dp(148f)
                    val heroHeight = bodyHeight - if (separateStats) dp(46f) else 0f
                    val photoLimit = if (identityLines == 0 && (separateStats || !hasMetrics)) r.width() else r.width() * .42f
                    val photo = minOf(heroHeight - dp(6f), photoLimit, dp(138f))
                    val hasSideContent = identityLines > 0 || (hasMetrics && !separateStats)
                    val photoLeft = if (hasSideContent) r.left else r.centerX() - photo / 2f
                    val x = if (d.profileShowAvatar) r.left + photo + dp(16f) else r.left
                    val nameSize = if (bodyHeight >= dp(148f)) 26f else 22f
                    val identityHeight = dp(when {
                        identityLines == 2 -> nameSize + 20f
                        identityLines == 1 -> nameSize + 4f
                        else -> 0f
                    })
                    val stackHeight = identityHeight + if (hasMetrics && !separateStats) dp(34f) else 0f
                    val y = r.top + (heroHeight - stackHeight).coerceAtLeast(0f) / 2f
                    if (d.profileShowAvatar) avatar(photoLeft, r.top + (heroHeight - photo) / 2f, photo)
                    identityBlock(x, y, r.right - x, nameSize)
                    if (separateStats) stats(r.left, footerTop - dp(38f), r.width(), 21f)
                    else stats(x, y + identityHeight, r.right - x, 18f)
                }
                else -> {
                    val showStats = hasMetrics && bodyHeight >= dp(66f)
                    val heroHeight = bodyHeight - if (showStats) dp(40f) else 0f
                    val compact = heroHeight < dp(40f)
                    val showPhoto = d.profileShowAvatar && r.width() >= dp(120f)
                    val photo = minOf(dp(54f), r.width() * .36f, heroHeight)
                    val x = if (showPhoto) r.left + photo + dp(9f) else r.left
                    val textHeight = dp(when {
                        identityLines < 2 -> 18f
                        compact -> 28f
                        else -> 34f
                    })
                    val y = r.top + (heroHeight - textHeight).coerceAtLeast(0f) / 2f
                    if (showPhoto) {
                        val left = if (identityLines > 0) r.left else r.centerX() - photo / 2f
                        avatar(left, r.top + (heroHeight - photo) / 2f, photo)
                    }
                    identityBlock(x, y, r.right - x, if (compact) 14f else 16f, compact)
                    if (showStats) stats(r.left, footerTop - dp(34f), r.width(), 19f)
                }
            }

            if (dock.isNotEmpty()) {
                val slot = r.width() / dock.size
                val centerY = footerTop + dp(28f)
                dock.forEachIndexed { i, item ->
                    val centerX = r.left + slot * (i + .5f)
                    val halfWidth = min(slot * .42f, dp(34f))
                    chip(RectF(centerX - halfWidth, centerY - dp(13f),
                        centerX + halfWidth, centerY + dp(13f)), 13f)
                    ProfileIcons.draw(c, item.url, centerX, centerY, dp(16f), colors.textPrimary)
                }
            }
        }

        fun avatar(x: Float, y: Float, size: Float) {
            if (size <= 0f) return
            val rect = RectF(x, y, x + size, y + size)
            val radius = min(dp(14f), size * .23f)
            chip(rect, radius / s, accented = true)
            rect.inset(min(dp(2.5f), size * .10f), min(dp(2.5f), size * .10f))
            val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            if (avatar != null) {
                val shader = BitmapShader(avatar, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                val scale = maxOf(rect.width() / avatar.width, rect.height() / avatar.height)
                val matrix = Matrix().apply {
                    setScale(scale, scale)
                    postTranslate(rect.centerX() - avatar.width * scale / 2, rect.centerY() - avatar.height * scale / 2)
                }
                shader.setLocalMatrix(matrix)
                p.shader = shader
                c.drawRoundRect(rect, radius, radius, p)
            } else {
                p.color = colors.levels[2]
                c.drawRoundRect(rect, radius, radius, p)
                line(data.contributions.username.take(1).uppercase(locale), x, y + size * .65f, size, size / s * .42f, center = true)
            }
        }
    }
}
