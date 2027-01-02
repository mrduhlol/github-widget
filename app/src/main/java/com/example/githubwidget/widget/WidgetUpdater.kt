package com.example.githubwidget.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import com.example.githubwidget.design.WidgetLayout
import android.graphics.Bitmap
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import com.example.githubwidget.MainActivity
import com.example.githubwidget.R
import com.example.githubwidget.data.AppLocale
import com.example.githubwidget.data.Repository
import com.example.githubwidget.data.RefreshState
import com.example.githubwidget.data.ReviewInbox
import com.example.githubwidget.data.ReviewInboxState
import com.example.githubwidget.data.ReviewRequest
import com.example.githubwidget.design.Background
import com.example.githubwidget.design.NumberFont
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.design.WidgetStyle
import java.text.NumberFormat
import java.time.LocalDate
import java.time.ZoneOffset

/** Renders the current design + data into every placed widget. */
object WidgetUpdater {

    private const val PREFS = "gh_widget_ids"
    private const val KEY_DRAWN = "drawn"
    private val renderLock = Any()
    private data class RenderState(
        val account: Repository.AccountSnapshot,
        val design: WidgetDesign,
        val font: NumberFont,
        val inbox: ReviewInboxState?,
    )

    private data class RenderKey(
        val layout: WidgetLayout,
        val style: WidgetStyle,
        val width: Float,
        val height: Float,
        val dark: Boolean,
        val pixelBudget: Int,
        val inbox: ReviewInboxState?,
        val today: LocalDate,
    )

    fun widgetIds(context: Context): IntArray =
        WidgetKind.entries.flatMap { kind ->
            AppWidgetManager.getInstance(context).getAppWidgetIds(kind.component(context)).toList()
        }.toIntArray()

    fun hasWidgets(context: Context) = widgetIds(context).isNotEmpty()

    internal fun streakIds(context: Context): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(WidgetKind.STREAK.component(context))

    internal fun calendarRolloverIds(context: Context): IntArray =
        streakIds(context) + AppWidgetManager.getInstance(context)
            .getAppWidgetIds(WidgetKind.CONTRIBUTIONS.component(context))

    internal fun reviewInboxIds(context: Context): IntArray =
        AppWidgetManager.getInstance(context).let { manager ->
            WidgetKind.entries.filter { it.layout?.isReviewWidget == true }.flatMap { kind ->
                manager.getAppWidgetIds(kind.component(context)).asIterable()
            }.toIntArray()
        }

    fun updateAll(context: Context) = update(context, widgetIds(context))

    fun update(context: Context, ids: IntArray) {
        if (ids.isEmpty()) return
        Repository.init(context)
        val localizedContext = AppLocale.wrap(context)
        val mgr = AppWidgetManager.getInstance(context)
        val needsRollover = synchronized(renderLock) {
            // Widgets of the same size look identical, so each layer pair is drawn once per pass.
            val drawn = HashMap<RenderKey, WidgetRenderer.RenderedLayers>()
            var needsRollover = false
            val account = Repository.snapshot()
            val state = RenderState(
                account, Repository.design.value, Repository.numberFont.value,
                ReviewInbox.cached(context, account.username),
            )
            for (id in ids) {
                val info = mgr.getAppWidgetInfo(id) ?: continue
                val kind = WidgetKind.entries.firstOrNull { it.component(context) == info.provider } ?: continue
                if (kind == WidgetKind.STREAK || kind == WidgetKind.CONTRIBUTIONS) needsRollover = true
                runCatching {
                    val density = context.resources.displayMetrics.density
                    val fallback = SizeF(info.minWidth / density, info.minHeight / density)
                    val options = mgr.getAppWidgetOptions(id)
                    try {
                        mgr.updateAppWidget(id, build(context, localizedContext, id, options, drawn, kind, state, fallback))
                    } catch (error: RuntimeException) {
                        // Some launchers reject updates containing several full-size bitmaps.
                        Log.w("GHWidget", "Retrying widget $id with one compact layout", error)
                        val size = normalizeHostSize(
                            sizeDp(context, options, fallback),
                            context.resources.displayMetrics.widthPixels / density,
                            context.resources.displayMetrics.heightPixels / density,
                            density,
                            isLandscape(context),
                        )
                        mgr.updateAppWidget(id, buildSize(context, localizedContext, id, size, drawn, 260_000, kind, state))
                    }
                    markDrawn(context, id)
                }
                    .onFailure {
                        Log.e("GHWidget", "Could not render widget $id", it)
                        // Replace the launcher's initial loading view with a way back into the app.
                        runCatching {
                            val fallback = RemoteViews(context.packageName, R.layout.widget_loading)
                            fallback.setTextViewText(R.id.widget_loading_text, localizedContext.getString(R.string.widget_error_display))
                            fallback.setOnClickPendingIntent(R.id.widget_loading_text, PendingIntent.getActivity(
                                context, 0, Intent(context, MainActivity::class.java)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                            ))
                            mgr.updateAppWidget(id, fallback)
                        }.onFailure { fallbackError -> Log.e("GHWidget", "Could not show widget recovery view $id", fallbackError) }
                    }
            }
            needsRollover
        }
        if (needsRollover && Repository.hasUser) StreakRolloverWorker.schedule(context)
    }

    /** Current orientation size for callers that need a single preview. */
    fun sizeDp(context: Context, options: Bundle?, fallback: SizeF = SizeF(320f, 160f)): SizeF {
        val legacy = legacySize(options, isLandscape(context), fallback)
        val sizes = exactSizes(options)
        if (sizes.isNotEmpty()) {
            // OPTION_APPWIDGET_SIZES is unordered; choose by bounds, never list position.
            return sizes.minBy { kotlin.math.abs(it.width - legacy.width) + kotlin.math.abs(it.height - legacy.height) }
        }
        return legacy
    }

    private fun isLandscape(context: Context) =
        context.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    /** Android 12+ supplies all sizes the host can use, including foldable states. */
    internal fun exactSizes(options: Bundle?): List<SizeF> {
        if (options == null || android.os.Build.VERSION.SDK_INT < 31) return emptyList()
        @Suppress("DEPRECATION")
        val sizes: ArrayList<SizeF>? = if (android.os.Build.VERSION.SDK_INT >= 33) {
            options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
        } else {
            options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES)
        }
        return sizes.orEmpty().filter {
            it.width.isFinite() && it.height.isFinite() && it.width > 0 && it.height > 0
        }.distinct().take(16) // RemoteViews supports at most 16 size variants.
    }

    /** Width and height bounds belong to opposite orientations, not one rectangle. */
    internal fun legacySize(options: Bundle?, landscape: Boolean, fallback: SizeF = SizeF(320f, 160f)): SizeF {
        fun positive(key: String, fallback: Float) =
            options?.getInt(key)?.takeIf { it > 0 }?.toFloat() ?: fallback
        val portraitW = positive(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,
            positive(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, fallback.width.takeIf { it > 0f } ?: 320f))
        val landscapeH = positive(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,
            positive(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, fallback.height.takeIf { it > 0f } ?: 160f))
        val landscapeW = positive(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, portraitW)
        val portraitH = positive(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, landscapeH)
        return if (landscape) SizeF(landscapeW, landscapeH) else SizeF(portraitW, portraitH)
    }

    /**
     * Corrects a launcher that reports raw pixels instead of dp, then caps the
     * result to the display. A widget cannot exceed its screen. Floors at 1dp
     * so degenerate options cannot blank the drawing.
     */
    internal fun normalizeSizeToDisplay(
        w: Float,
        h: Float,
        maxW: Float,
        maxH: Float,
        density: Float,
    ): Pair<Float, Float> {
        val safeDensity = density.takeIf { it.isFinite() && it > 0f } ?: 1f
        val candidateW = if (safeDensity >= 1.5f && w > maxW * 1.25f && w / safeDensity <= maxW) w / safeDensity else w
        val candidateH = if (safeDensity >= 1.5f && h > maxH * 1.25f && h / safeDensity <= maxH) h / safeDensity else h
        return candidateW.coerceIn(1f, maxOf(1f, maxW)) to
            candidateH.coerceIn(1f, maxOf(1f, maxH))
    }

    /** Use the expected host orientation, not the currently open activity's width. */
    internal fun normalizeHostSize(
        size: SizeF,
        displayWidth: Float,
        displayHeight: Float,
        density: Float,
        landscape: Boolean?,
    ): SizeF {
        val short = minOf(displayWidth, displayHeight)
        val long = maxOf(displayWidth, displayHeight)
        // Unmatched exact sizes may describe a foldable state or another screen
        // orientation. Only reject dimensions exceeding either screen orientation.
        val maxWidth = if (landscape == false) short else long
        val maxHeight = if (landscape == true) short else long
        val (width, height) = normalizeSizeToDisplay(size.width, size.height, maxWidth, maxHeight, density)
        return SizeF(width, height)
    }

    private fun build(
        context: Context,
        localizedContext: Context,
        id: Int,
        options: Bundle?,
        drawn: MutableMap<RenderKey, WidgetRenderer.RenderedLayers>,
        kind: WidgetKind,
        state: RenderState,
        fallback: SizeF = SizeF(320f, 160f),
    ): RemoteViews {
        val dm = context.resources.displayMetrics
        val colorVariants = if (state.design.background == Background.AUTO) 2 else 1
        // All color bitmaps share one RemoteViews memory allowance. Leave
        // headroom under the host's 6 * screen pixels budget (ARGB uses 4 bytes).
        val screenPixels = dm.widthPixels.toLong() * dm.heightPixels
        val pixelBudget = (screenPixels / colorVariants)
            .coerceIn(1L, 1_100_000L).toInt()
        val landscape = isLandscape(context)
        val activeSize = sizeDp(context, options, fallback)
        val normalized = normalizeHostSize(
            activeSize, dm.widthPixels / dm.density, dm.heightPixels / dm.density, dm.density, landscape,
        )
        if (normalized != activeSize) {
            Log.w("GHWidget", "Corrected launcher bitmap size $activeSize to $normalized; host key retained")
        }
        return buildSize(context, localizedContext, id, normalized, drawn, pixelBudget, kind, state)
    }

    private fun buildSize(
        context: Context,
        localizedContext: Context,
        id: Int,
        size: SizeF,
        drawn: MutableMap<RenderKey, WidgetRenderer.RenderedLayers>,
        pixelBudget: Int,
        kind: WidgetKind,
        state: RenderState,
    ): RemoteViews {
        val shared = state.design
        val account = state.account
        val today = LocalDate.now(ZoneOffset.UTC)
        val design = shared.copy(layout = kind.resolvedLayout(shared.layout, shared.contributionLayout))
        val data = account.data
        val inbox = if (design.layout.isReviewWidget) state.inbox else null
        val placeholder = when {
            (data == null || kind == WidgetKind.STREAK) && account.username.isNotBlank() && account.refreshState is RefreshState.Failed ->
                WidgetRenderer.Placeholder.FAILED
            data != null -> WidgetRenderer.Placeholder.NONE
            account.username.isNotBlank() -> WidgetRenderer.Placeholder.LOADING
            else -> WidgetRenderer.Placeholder.SIGNED_OUT
        }
        fun render(dark: Boolean) = drawn.getOrPut(RenderKey(design.layout, design.activeStyle, size.width, size.height, dark, pixelBudget, inbox, today)) {
            WidgetRenderer.renderLayers(
                localizedContext, design, data, account.avatar, size.width, size.height, dark, placeholder,
                state.font, maxPixels = pixelBudget, inbox = inbox, today = today,
            )
        }

        val automaticTheme = design.background == Background.AUTO
        val views = RemoteViews(context.packageName, if (automaticTheme) R.layout.widget_root else R.layout.widget_root_single)
        // The layout shows one pair in light mode and the other in dark mode
        // (layout-night), so "Auto" follows the phone's theme instantly.
        // Background fills edge-to-edge (fitXY); content stays 1:1 unstretched (fitCenter).
        if (automaticTheme) {
            val light = render(dark = false)
            val dark = render(dark = true)
            views.setImageViewBitmap(R.id.widget_bg_light, light.background)
            views.setImageViewBitmap(R.id.widget_image_light, light.foreground)
            views.setImageViewBitmap(R.id.widget_bg_dark, dark.background)
            views.setImageViewBitmap(R.id.widget_image_dark, dark.foreground)
        } else {
            val layers = render(dark = true) // background choice decides the colors
            views.setImageViewBitmap(R.id.widget_bg_light, layers.background)
            views.setImageViewBitmap(R.id.widget_image_light, layers.foreground)
        }
        val queueRows = if (kind == WidgetKind.REVIEW_QUEUE) ReviewCardPainter.queueRows(inbox, size.height) else emptyList()
        val latestReview = when (kind) {
            WidgetKind.REVIEW_NEXT -> ReviewCardPainter.orderedRequests(inbox).firstOrNull()
            WidgetKind.REVIEW_QUEUE -> null
            else -> inbox?.results?.requests?.firstOrNull()
        }
        val locale = AppLocale.activeLocale(localizedContext)
        val numbers = NumberFormat.getIntegerInstance(locale)
        val layoutLabel = WidgetStrings.layoutLabel(localizedContext, design.layout)
        val desc = if (kind == WidgetKind.STREAK) StreakWidgetPainter.snapshot(data, placeholder).description(localizedContext) else inbox?.let {
            val total = it.results?.total
            when {
                total != null -> buildList {
                    add(
                        if (total == 1) localizedContext.getString(R.string.widget_review_cd_count_one, layoutLabel)
                        else localizedContext.getString(R.string.widget_review_cd_count_many, layoutLabel, numbers.format(total)),
                    )
                    latestReview?.let { request ->
                        add(localizedContext.getString(R.string.widget_review_cd_open_item, request.title, request.repository))
                        request.excerpt?.let { excerpt ->
                            add(localizedContext.getString(R.string.widget_review_cd_excerpt, excerpt))
                        }
                    }
                    if (it.failed) add(localizedContext.getString(R.string.widget_review_cd_last_check))
                }.joinToString(" ")
                it.failed -> localizedContext.getString(R.string.widget_review_cd_failed, layoutLabel)
                it.username.isBlank() -> localizedContext.getString(R.string.widget_review_cd_signed_out, layoutLabel)
                else -> localizedContext.getString(R.string.widget_review_cd_checking, layoutLabel)
            }
        } ?: data?.let { FocusWidgetPainter.accessibilityText(localizedContext, design, it, today) } ?: when (placeholder) {
            WidgetRenderer.Placeholder.FAILED -> localizedContext.getString(R.string.widget_cd_placeholder_failed, layoutLabel)
            WidgetRenderer.Placeholder.LOADING -> localizedContext.getString(R.string.widget_cd_placeholder_loading, layoutLabel)
            else -> localizedContext.getString(R.string.widget_cd_placeholder_setup, layoutLabel)
        }
        val openStats = kind == WidgetKind.CONTRIBUTIONS && data != null
        val contentDescription = if (openStats) {
            "$desc ${localizedContext.getString(R.string.widget_contributions_stats_hint)}"
        } else desc
        views.setContentDescription(R.id.widget_image_light, contentDescription)
        if (automaticTheme) views.setContentDescription(R.id.widget_image_dark, contentDescription)

        val open = PendingIntent.getActivity(
            context, 100 + kind.ordinal,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_WIDGET_STATS, openStats)
                .putExtra(MainActivity.EXTRA_WIDGET_LAYOUT, design.layout.name)
                .putExtra(MainActivity.EXTRA_WIDGET_PORTRAIT, kind == WidgetKind.PORTRAIT_PROFILE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fun openReview(request: ReviewRequest): PendingIntent = PendingIntent.getActivity(
            context, 0, Intent(Intent.ACTION_VIEW, android.net.Uri.parse(request.url)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_root, latestReview?.let(::openReview) ?: open)
        if (kind == WidgetKind.REVIEW_QUEUE) {
            views.removeAllViews(R.id.widget_review_rows)
            views.setViewVisibility(R.id.widget_review_rows, if (queueRows.isEmpty()) View.GONE else View.VISIBLE)
            if (queueRows.isNotEmpty()) {
                // The painter and the overlay both give the header and each row equal height.
                views.addView(R.id.widget_review_rows, RemoteViews(context.packageName, R.layout.widget_review_row))
                queueRows.forEach { request ->
                    val row = RemoteViews(context.packageName, R.layout.widget_review_row)
                    row.setContentDescription(
                        R.id.widget_review_row,
                        localizedContext.getString(R.string.widget_review_row_cd, request.title, request.repository, request.number),
                    )
                    row.setOnClickPendingIntent(R.id.widget_review_row, openReview(request))
                    views.addView(R.id.widget_review_rows, row)
                }
            }
        }
        views.removeAllViews(R.id.widget_connections)
        if (design.layout == WidgetLayout.PROFILE && data != null) {
            val pad = WidgetRenderer.contentPaddingDp(size.width, size.height)
            val dock = FocusWidgetPainter.profileDock(size.width - 2 * pad, size.height - 2 * pad, design, data, localizedContext)
            views.setViewVisibility(R.id.widget_connections, if (dock.isEmpty()) View.GONE else View.VISIBLE)
            val px = (pad * context.resources.displayMetrics.density).toInt()
            val bottomPad = (pad - FocusWidgetPainter.PROFILE_FOOTER_OFFSET).coerceAtLeast(0f)
            views.setViewPadding(R.id.widget_connections, px, 0, px,
                (bottomPad * context.resources.displayMetrics.density).toInt())
            dock.forEach { item ->
                val button = RemoteViews(context.packageName, R.layout.widget_connection)
                button.setContentDescription(
                    R.id.widget_connection,
                    item.url?.let {
                        localizedContext.getString(R.string.widget_profile_open_connection_cd, ProfileIcons.label(it, localizedContext), it)
                    } ?: item.label,
                )
                val action = item.url?.let { url ->
                    PendingIntent.getActivity(context, 0,
                        Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                } ?: open
                button.setOnClickPendingIntent(R.id.widget_connection, action)
                views.addView(R.id.widget_connections, button)
            }
        }
        return views
    }

    private fun markDrawn(context: Context, id: Int) {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val set = p.getStringSet(KEY_DRAWN, emptySet()).orEmpty()
        val key = id.toString()
        if (key !in set) p.edit().putStringSet(KEY_DRAWN, set + key).apply()
    }

    /** True if this widget has been drawn before, i.e. the user is re-configuring it. */
    fun wasDrawn(context: Context, id: Int): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY_DRAWN, emptySet())!!.contains(id.toString())

    fun forget(context: Context, ids: IntArray) {
        synchronized(renderLock) {
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val set = p.getStringSet(KEY_DRAWN, emptySet())!!.toMutableSet()
            if (set.removeAll(ids.map { it.toString() }.toSet())) p.edit().putStringSet(KEY_DRAWN, set).apply()
        }
    }
}
