package com.example.githubwidget

import android.content.Context
import android.os.Bundle
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.example.githubwidget.data.AppLocale
import com.example.githubwidget.design.WidgetLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.githubwidget.data.Repository
import com.example.githubwidget.ui.AppRoot
import com.example.githubwidget.ui.theme.GhTheme
import com.example.githubwidget.widget.RefreshWorker

class MainActivity : ComponentActivity() {
    private var widgetOpenRequest by mutableIntStateOf(0)
    private var requestedLayout by mutableStateOf<WidgetLayout?>(null)
    private var requestedPortrait by mutableStateOf(false)
    private var requestedStats by mutableStateOf(false)

    companion object {
        const val EXTRA_WIDGET_LAYOUT = "widget_layout"
        const val EXTRA_WIDGET_PORTRAIT = "widget_portrait"
        const val EXTRA_WIDGET_STATS = "widget_stats"
    }

    private fun openWidget(intent: Intent?) {
        val stats = intent?.getBooleanExtra(EXTRA_WIDGET_STATS, false) == true
        val layout = WidgetLayout.entries.firstOrNull { it.name == intent?.getStringExtra(EXTRA_WIDGET_LAYOUT) }
        if (!stats && layout == null) return
        requestedStats = stats
        requestedLayout = layout
        requestedPortrait = intent?.getBooleanExtra(EXTRA_WIDGET_PORTRAIT, false) == true
        widgetOpenRequest++
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openWidget(intent)
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        Repository.init(this)
        if (savedInstanceState == null) openWidget(intent)
        setContent {
            GhTheme {
                AppRoot(widgetOpenRequest, requestedLayout, requestedPortrait, requestedStats)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Opening the app is the user's way of saying "show me the latest".
        if (Repository.hasUser) {
            if (Repository.isStale(maxAgeMinutes = 10)) Repository.refreshAsync()
            RefreshWorker.schedule(this, Repository.refreshHours.value)
        }
    }
}
