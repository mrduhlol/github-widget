package com.example.githubwidget

import android.app.Application
import android.content.res.Configuration
import com.example.githubwidget.data.AppLocale
import com.example.githubwidget.data.Repository
import com.example.githubwidget.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var lastLocaleTag: String? = null

    override fun onCreate() {
        super.onCreate()
        Repository.init(this)
        lastLocaleTag = currentEffectiveLocaleTag()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Repository.init(this)
        Repository.syncLanguage(this)
        val nextLocaleTag = currentEffectiveLocaleTag()
        if (nextLocaleTag != lastLocaleTag) {
            lastLocaleTag = nextLocaleTag
            scope.launch { WidgetUpdater.updateAll(this@App) }
        }
    }

    private fun currentEffectiveLocaleTag(): String =
        AppLocale.activeLocale(AppLocale.wrap(this)).toLanguageTag()
}
