package com.example.githubwidget.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.LocaleList
import com.example.githubwidget.data.Repository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Repaints all placed home-screen widgets whenever the device language or
 * Android 13+ per-app language changes, even if the app process was not running.
 */
class WidgetLocaleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val isAppLocaleChange = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            action == Intent.ACTION_APPLICATION_LOCALE_CHANGED
        if (action != Intent.ACTION_LOCALE_CHANGED && !isAppLocaleChange) return

        val localeListOverride = if (isAppLocaleChange && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(Intent.EXTRA_LOCALE_LIST, LocaleList::class.java)
        } else {
            null
        }

        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                handleLocaleChange(context, isAppLocaleChange, localeListOverride)
            } finally {
                pending?.finish()
            }
        }
    }

    internal companion object {
        fun handleLocaleChange(
            context: Context,
            syncPerAppLocale: Boolean = false,
            localeListOverride: LocaleList? = null,
        ) {
            Repository.init(context)
            if (syncPerAppLocale) {
                Repository.syncLanguage(context, localeListOverride)
            }
            WidgetUpdater.updateAll(context)
        }
    }
}
