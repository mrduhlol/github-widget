package com.example.githubwidget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.example.githubwidget.data.Repository
import com.example.githubwidget.design.WidgetLayout
import com.example.githubwidget.ui.components.WidgetPinning
import com.example.githubwidget.widget.RefreshWorker
import com.example.githubwidget.widget.WidgetKind
import com.example.githubwidget.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The home-screen widget. Paints instantly from the local cache, then lets
 * [RefreshWorker] fetch fresh data in the background.
 *
 * The class name is kept from v2 so widgets already placed keep working.
 */
open class ContributionWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_PINNED -> {
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                val mgr = AppWidgetManager.getInstance(context)
                val provider = intent.component ?: return
                paint(context, refresh = true) {
                    val registered = awaitRegistration(mgr, intArrayOf(id), provider)
                    val pinnedIds = if (registered.isNotEmpty()) registered else mgr.getAppWidgetIds(provider)
                    val requested = intent.getStringExtra("gh_widget_pin_layout")
                    val layout = WidgetLayout.entries.firstOrNull { it.name == requested }
                    if (pinnedIds.isNotEmpty() && layout != null &&
                        provider == WidgetKind.CONTRIBUTIONS.component(context) &&
                        WidgetKind.forLayout(layout) == WidgetKind.CONTRIBUTIONS
                    ) {
                        withContext(Dispatchers.Main.immediate) {
                            Repository.init(context)
                            Repository.updateDesign { it.copy(layout = layout) }
                        }
                    }
                    pinnedIds
                }
            }
            ACTION_CONTRIBUTION_TAP -> onContributionTap(context, intent)
        }
    }

    // Handle PendingIntents held by launchers from before the widget was redrawn.
    private fun onContributionTap(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (AppWidgetManager.getInstance(context).getAppWidgetInfo(id)?.provider != WidgetKind.CONTRIBUTIONS.component(context)) return
        context.startActivity(Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_WIDGET_STATS, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
    }

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        paint(context, refresh = true) { awaitRegistration(mgr, ids, ComponentName(context, javaClass)) }
    }

    private suspend fun awaitRegistration(
        manager: AppWidgetManager,
        ids: IntArray,
        provider: ComponentName,
    ): IntArray {
        fun registeredIds() = ids.filter { manager.getAppWidgetInfo(it)?.provider == provider }.toIntArray()
        var registered = registeredIds()
        // Some hosts announce new widgets before their IDs are queryable.
        for (waitMs in REGISTRATION_DELAYS_MS) {
            if (registered.size == ids.size) break
            delay(waitMs)
            registered = registeredIds()
        }
        return registered
    }

    /** Redraw at the new size when the user resizes the widget. */
    override fun onAppWidgetOptionsChanged(context: Context, mgr: AppWidgetManager, id: Int, newOptions: Bundle) {
        paint(context) { intArrayOf(id) }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        WidgetUpdater.forget(context, ids)
        WidgetPinning.notifyPlacementChanged()
    }

    private fun paint(context: Context, refresh: Boolean = false, resolveIds: suspend () -> IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val ids = resolveIds()
                if (ids.isEmpty()) return@launch
                WidgetUpdater.update(context, ids)
                if (refresh) {
                    WidgetPinning.notifyPlacementChanged()
                    scheduleRefresh(context, this@ContributionWidgetProvider is ReviewInboxWidgetProvider ||
                        this@ContributionWidgetProvider is StreakWidgetProvider)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        internal fun scheduleRefresh(context: Context, force: Boolean) {
            Repository.init(context)
            if (!Repository.hasUser) return
            RefreshWorker.schedule(context, Repository.refreshHours.value)
            if (force || Repository.isStale()) RefreshWorker.runOnce(context)
        }

        internal const val ACTION_PINNED = "com.example.githubwidget.action.PINNED"
        internal const val ACTION_CONTRIBUTION_TAP = "com.example.githubwidget.action.CONTRIBUTION_TAP"
        private val REGISTRATION_DELAYS_MS = longArrayOf(100, 200, 400, 800)
    }
}
