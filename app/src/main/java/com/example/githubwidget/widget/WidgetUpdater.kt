package com.example.githubwidget.widget

import android.animation.ValueAnimator
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import com.example.githubwidget.design.WidgetLayout
import android.graphics.Bitmap
import android.os.SystemClock
import android.os.Bundle
import android.util.Log
import android.util.SizeF
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.widget.RemoteViews
import com.example.githubwidget.ContributionWidgetProvider
import com.example.githubwidget.MainActivity
import com.example.githubwidget.R
import com.example.githubwidget.data.Repository
import com.example.githubwidget.data.RefreshState
import com.example.githubwidget.data.ReviewInbox
import com.example.githubwidget.data.ReviewInboxState
import com.example.githubwidget.data.ReviewRequest
import com.example.githubwidget.design.Background
import com.example.githubwidget.design.WidgetStyle
import kotlinx.coroutines.delay

/** Renders the current design + data into every placed widget. */
object WidgetUpdater {

    private const val PREFS = "gh_widget_ids"
    private const val KEY_DRAWN = "drawn"
    private const val REPLAY_FRAME_MS = 40L
    private const val REPLAY_PIXEL_BUDGET = 240_000L
    private val renderLock = Any()
    private val activeReplays = mutableMapOf<Int, Any>()
    private data class RenderKey(
        val layout: WidgetLayout,
        val style: WidgetStyle,
        val width: Float,
        val height: Float,
        val dark: Boolean,
        val pixelBudget: Int,
        val inbox: ReviewInboxState?,
    )

    fun widgetIds(context: Context): IntArray =
        WidgetKind.entries.flatMap { kind ->
            AppWidgetManager.getInstance(context).getAppWidgetIds(kind.component(context)).toList()
        }.toIntArray()

    fun hasWidgets(context: Context) = widgetIds(context).isNotEmpty()

    internal fun streakIds(context: Context): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(WidgetKind.STREAK.component(context))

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
        val mgr = AppWidgetManager.getInstance(context)
        // Widgets of the same size look identical, so each layer pair is drawn once per pass.
        val drawn = HashMap<RenderKey, WidgetRenderer.RenderedLayers>()
        var hasStreak = false
        for (id in ids) {
            val info = mgr.getAppWidgetInfo(id) ?: continue
            val kind = WidgetKind.entries.firstOrNull { it.component(context) == info.provider } ?: continue
            if (kind == WidgetKind.STREAK) hasStreak = true
            runCatching {
                synchronized(renderLock) {
                    val density = context.resources.displayMetrics.density
                    val fallback = SizeF(info.minWidth / density, info.minHeight / density)
                    val options = mgr.getAppWidgetOptions(id)
                    try {
                        mgr.updateAppWidget(id, build(context, id, options, drawn, kind, fallback = fallback))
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
                        mgr.updateAppWidget(id, buildSize(context, id, size, drawn, 80_000, kind, null))
                    }
                    activeReplays.remove(id)
                    markDrawn(context, id)
                }
            }
                .onFailure {
                    Log.e("GHWidget", "Could not render widget $id", it)
                    // Replace the launcher's initial loading view with a way back into the app.
                    runCatching {
                        val fallback = RemoteViews(context.packageName, R.layout.widget_loading)
                        fallback.setTextViewText(R.id.widget_loading_text, "Couldn't display widget. Tap to open GH Widgets.")
                        fallback.setOnClickPendingIntent(R.id.widget_loading_text, PendingIntent.getActivity(
                            context, 0, Intent(context, MainActivity::class.java)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        ))
                        mgr.updateAppWidget(id, fallback)
                    }.onFailure { fallbackError -> Log.e("GHWidget", "Could not show widget recovery view $id", fallbackError) }
                }
        }
        if (hasStreak && Repository.hasUser) StreakRolloverWorker.schedule(context)
    }

    internal suspend fun replay(context: Context, id: Int) {
        if (!ValueAnimator.areAnimatorsEnabled() || Repository.data.value == null) return
        val mgr = AppWidgetManager.getInstance(context)
        val kind = WidgetKind.CONTRIBUTIONS
        if (mgr.getAppWidgetInfo(id)?.provider != kind.component(context)) return
        val replay = Any()
        synchronized(renderLock) { activeReplays[id] = replay }
        val started = SystemClock.uptimeMillis()
        try {
            while (true) {
                val elapsed = SystemClock.uptimeMillis() - started
                if (elapsed >= GraphPainter.REPLAY_DURATION_MS) break
                synchronized(renderLock) {
                    if (activeReplays[id] !== replay) return
                    val frame = build(context, id, mgr.getAppWidgetOptions(id), HashMap(), kind, elapsed)
                    mgr.updateAppWidget(id, frame)
                }
                val next = minOf(elapsed + REPLAY_FRAME_MS, GraphPainter.REPLAY_DURATION_MS)
                delay((started + next - SystemClock.uptimeMillis()).coerceAtLeast(0L))
            }
        } catch (error: RuntimeException) {
            Log.e("GHWidget", "Could not replay contributions for widget $id", error)
        } finally {
            synchronized(renderLock) {
                if (activeReplays[id] === replay) {
                    activeReplays.remove(id)
                    update(context, intArrayOf(id))
                }
            }
        }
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
        val candidateW = if (w > maxW && w / safeDensity <= maxW) w / safeDensity else w
        val candidateH = if (h > maxH && h / safeDensity <= maxH) h / safeDensity else h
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
        id: Int,
        options: Bundle?,
        drawn: MutableMap<RenderKey, WidgetRenderer.RenderedLayers>,
        kind: WidgetKind,
        replayElapsedMs: Long? = null,
        fallback: SizeF = SizeF(320f, 160f),
    ): RemoteViews {
        val sizes = exactSizes(options)
        val variantCount = if (sizes.isEmpty()) 2 else sizes.size
        val dm = context.resources.displayMetrics
        val colorVariants = if (Repository.design.value.background == Background.AUTO) 2 else 1
        // All size/color bitmaps share one RemoteViews memory allowance. Leave
        // headroom under the host's 6 * screen pixels budget (ARGB uses 4 bytes).
        val screenPixels = dm.widthPixels.toLong() * dm.heightPixels
        // Keep the repeated bitmap transfers small while the launcher displays the replay.
        val availablePixels = if (replayElapsedMs != null) minOf(screenPixels, REPLAY_PIXEL_BUDGET) else screenPixels
        val pixelBudget = (availablePixels / (variantCount * colorVariants))
            .coerceIn(1L, 1_100_000L).toInt()
        val portrait = legacySize(options, false, fallback)
        val landscape = legacySize(options, true, fallback)
        fun views(size: SizeF, landscapeMode: Boolean?): RemoteViews {
            val normalized = normalizeHostSize(
                size, dm.widthPixels / dm.density, dm.heightPixels / dm.density, dm.density, landscapeMode,
            )
            if (normalized != size) {
                Log.w("GHWidget", "Corrected launcher bitmap size $size to $normalized; host key retained")
            }
            return buildSize(context, id, normalized, drawn, pixelBudget, kind, replayElapsedMs)
        }
        return if (android.os.Build.VERSION.SDK_INT >= 31 && sizes.isNotEmpty()) {
            RemoteViews(sizes.associateWith { size ->
                // Legacy bounds are integer dp; exact host dimensions can be fractional.
                fun matches(bounds: SizeF) = kotlin.math.abs(size.width - bounds.width) <= 1f &&
                    kotlin.math.abs(size.height - bounds.height) <= 1f
                val landscapeMode = when {
                    matches(portrait) && matches(landscape) -> isLandscape(context)
                    matches(portrait) -> false
                    matches(landscape) -> true
                    else -> null
                }
                views(size, landscapeMode)
            })
        } else {
            // Android 8–11 hosts select the appropriate variant when rotated.
            RemoteViews(views(landscape, true), views(portrait, false))
        }
    }

    private fun buildSize(
        context: Context,
        id: Int,
        size: SizeF,
        drawn: MutableMap<RenderKey, WidgetRenderer.RenderedLayers>,
        pixelBudget: Int,
        kind: WidgetKind,
        replayElapsedMs: Long?,
    ): RemoteViews {
        val shared = Repository.design.value
        val design = shared.copy(layout = kind.resolvedLayout(shared.layout, shared.contributionLayout))
        val data = Repository.data.value
        val inbox = if (design.layout.isReviewWidget) ReviewInbox.cached(context, Repository.username.value) else null
        val placeholder = when {
            (data == null || kind == WidgetKind.STREAK) && Repository.hasUser && Repository.refreshState.value is RefreshState.Failed ->
                WidgetRenderer.Placeholder.FAILED
            data != null -> WidgetRenderer.Placeholder.NONE
            Repository.hasUser -> WidgetRenderer.Placeholder.LOADING
            else -> WidgetRenderer.Placeholder.SIGNED_OUT
        }
        fun render(dark: Boolean) = drawn.getOrPut(RenderKey(design.layout, design.activeStyle, size.width, size.height, dark, pixelBudget, inbox)) {
            WidgetRenderer.renderLayers(
                context, design, data, Repository.avatar.value, size.width, size.height, dark, placeholder,
                Repository.numberFont.value, maxPixels = pixelBudget, inbox = inbox, replayElapsedMs = replayElapsedMs,
            )
        }

        val views = RemoteViews(context.packageName, R.layout.widget_root)
        // The layout shows one pair in light mode and the other in dark mode
        // (layout-night), so "Auto" follows the phone's theme instantly.
        // Background fills edge-to-edge (fitXY); content stays 1:1 unstretched (fitCenter).
        if (design.background == Background.AUTO) {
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
            views.setImageViewBitmap(R.id.widget_bg_dark, layers.background)
            views.setImageViewBitmap(R.id.widget_image_dark, layers.foreground)
        }
        val queueRows = if (kind == WidgetKind.REVIEW_QUEUE) ReviewCardPainter.queueRows(inbox, size.height) else emptyList()
        val latestReview = when (kind) {
            WidgetKind.REVIEW_NEXT -> ReviewCardPainter.orderedRequests(inbox).firstOrNull()
            WidgetKind.REVIEW_QUEUE -> null
            else -> inbox?.results?.requests?.firstOrNull()
        }
        val reviewLabel = design.layout.label
        val desc = if (kind == WidgetKind.STREAK) StreakWidgetPainter.snapshot(data, placeholder).description() else inbox?.let {
            val total = it.results?.total
            when {
                total != null -> "$reviewLabel. $total public review requests." +
                    (latestReview?.let { request ->
                        " Open ${request.title}, ${request.repository}." +
                            (request.excerpt?.let { " Description: $it" } ?: "")
                    } ?: "") +
                    if (it.failed) " Showing the last check." else ""
                it.failed -> "$reviewLabel. Couldn't check for review requests."
                it.username.isBlank() -> "$reviewLabel. Tap to connect a GitHub profile."
                else -> "$reviewLabel. Checking for public review requests."
            }
        } ?: data?.let { FocusWidgetPainter.accessibilityText(design, it) } ?: when (placeholder) {
            WidgetRenderer.Placeholder.FAILED -> "${design.layout.label}. Couldn't load GitHub activity."
            WidgetRenderer.Placeholder.LOADING -> "${design.layout.label}. Loading GitHub activity."
            else -> "${design.layout.label}. Tap to set up."
        }
        val replayEnabled = kind == WidgetKind.CONTRIBUTIONS && data != null
        val touchExploration = replayEnabled &&
            context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
        val contentDescription = when {
            touchExploration -> "$desc ${context.getString(R.string.widget_contributions_stats_hint)}"
            replayEnabled -> "$desc ${context.getString(R.string.widget_contributions_tap_hint)}"
            else -> desc
        }
        views.setContentDescription(R.id.widget_image_light, contentDescription)
        views.setContentDescription(R.id.widget_image_dark, contentDescription)

        val open = PendingIntent.getActivity(
            context, 100 + kind.ordinal,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_WIDGET_LAYOUT, design.layout.name)
                .putExtra(MainActivity.EXTRA_WIDGET_PORTRAIT, kind == WidgetKind.PORTRAIT_PROFILE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fun openReview(request: ReviewRequest): PendingIntent = PendingIntent.getActivity(
            context, 0, Intent(Intent.ACTION_VIEW, android.net.Uri.parse(request.url)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val contributionTap = if (replayEnabled) PendingIntent.getBroadcast(
            context, id,
            Intent(context, ContributionWidgetProvider::class.java)
                .setAction(ContributionWidgetProvider.ACTION_CONTRIBUTION_TAP)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ) else null
        views.setOnClickPendingIntent(R.id.widget_root, contributionTap ?: latestReview?.let(::openReview) ?: open)
        if (kind == WidgetKind.REVIEW_QUEUE) {
            views.removeAllViews(R.id.widget_review_rows)
            views.setViewVisibility(R.id.widget_review_rows, if (queueRows.isEmpty()) View.GONE else View.VISIBLE)
            if (queueRows.isNotEmpty()) {
                // The painter and the overlay both give the header and each row equal height.
                views.addView(R.id.widget_review_rows, RemoteViews(context.packageName, R.layout.widget_review_row))
                queueRows.forEach { request ->
                    val row = RemoteViews(context.packageName, R.layout.widget_review_row)
                    row.setContentDescription(R.id.widget_review_row, "Open ${request.title}, ${request.repository} #${request.number}")
                    row.setOnClickPendingIntent(R.id.widget_review_row, openReview(request))
                    views.addView(R.id.widget_review_rows, row)
                }
            }
        }
        views.removeAllViews(R.id.widget_connections)
        if (design.layout == WidgetLayout.PROFILE && data != null) {
            val pad = WidgetRenderer.contentPaddingDp(size.width, size.height)
            val dock = FocusWidgetPainter.profileDock(size.width - 2 * pad, size.height - 2 * pad, design, data)
            views.setViewVisibility(R.id.widget_connections, if (dock.isEmpty()) View.GONE else View.VISIBLE)
            val px = (pad * context.resources.displayMetrics.density).toInt()
            val bottomPad = (pad - FocusWidgetPainter.PROFILE_FOOTER_OFFSET).coerceAtLeast(0f)
            views.setViewPadding(R.id.widget_connections, px, 0, px,
                (bottomPad * context.resources.displayMetrics.density).toInt())
            dock.forEach { item ->
                val button = RemoteViews(context.packageName, R.layout.widget_connection)
                button.setContentDescription(R.id.widget_connection, item.url?.let { "Open ${ProfileIcons.label(it)}: $it" } ?: item.label)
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
            ids.forEach { activeReplays.remove(it) }
            val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val set = p.getStringSet(KEY_DRAWN, emptySet())!!.toMutableSet()
            if (set.removeAll(ids.map { it.toString() }.toSet())) p.edit().putStringSet(KEY_DRAWN, set).apply()
        }
    }
}
