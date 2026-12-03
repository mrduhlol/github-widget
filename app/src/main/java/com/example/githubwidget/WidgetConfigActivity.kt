package com.example.githubwidget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.example.githubwidget.data.Repository
import com.example.githubwidget.widget.WidgetKind
import com.example.githubwidget.widget.WidgetUpdater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Launched by the home screen when a widget is added (Android 11 and older)
 * or when the user picks "Customize" on a widget.
 *
 * There's nothing to fill in here: the widget is accepted right away and
 * the app opens if there's something to do (sign in, or customize).
 */
class WidgetConfigActivity : ComponentActivity() {

    private var reconfigure = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (id <= AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val manager = AppWidgetManager.getInstance(this)
        val provider = manager.getAppWidgetInfo(id)?.provider
        val kind = WidgetKind.entries.firstOrNull { it.component(this) == provider }
        if (kind == null) {
            finish()
            return
        }
        Repository.init(this)
        // Rendering marks the ID as drawn, so retain the original launch classification.
        reconfigure = savedInstanceState?.getBoolean(STATE_RECONFIGURE)
            ?: WidgetUpdater.wasDrawn(this, id)
        lifecycleScope.launch {
            withContext(Dispatchers.Default) {
                WidgetUpdater.update(applicationContext, intArrayOf(id))
                ContributionWidgetProvider.scheduleRefresh(
                    applicationContext, kind == WidgetKind.STREAK || kind.layout?.isReviewWidget == true,
                )
            }
            if (manager.getAppWidgetInfo(id)?.provider != provider) {
                finish()
                return@launch
            }
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
            if (!Repository.hasUser || reconfigure) {
                val layout = kind.resolvedLayout(Repository.design.value.layout, Repository.design.value.contributionLayout)
                startActivity(Intent(this@WidgetConfigActivity, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_WIDGET_LAYOUT, layout.name)
                    .putExtra(MainActivity.EXTRA_WIDGET_PORTRAIT, kind == WidgetKind.PORTRAIT_PROFILE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            finish()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_RECONFIGURE, reconfigure)
        super.onSaveInstanceState(outState)
    }

    private companion object {
        const val STATE_RECONFIGURE = "widget_config_reconfigure"
    }
}
