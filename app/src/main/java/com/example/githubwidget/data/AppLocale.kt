package com.example.githubwidget.data

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import java.util.Locale

/**
 * Supported in-app languages and locale wrapping for Android 8–14+.
 *
 * Empty [tag] means "follow system default". On Android 13+ (API 33),
 * selections also sync with [LocaleManager] so the system per-app language
 * setting stays consistent with the in-app picker.
 */
enum class AppLanguage(val tag: String, val nativeName: String) {
    SYSTEM("", ""),
    ENGLISH("en", "English"),
    SPANISH("es", "Español"),
    FRENCH("fr", "Français"),
    GERMAN("de", "Deutsch"),
    JAPANESE("ja", "日本語"),
    CHINESE_SIMPLIFIED("zh-CN", "简体中文"),
    HINDI("hi", "हिन्दी"),
    PORTUGUESE_BRAZIL("pt-BR", "Português (Brasil)");

    companion object {
        fun fromTag(tag: String?): AppLanguage {
            if (tag.isNullOrBlank()) return SYSTEM
            val normalized = tag.replace('_', '-')
            return entries.firstOrNull { it.tag.equals(normalized, ignoreCase = true) }
                ?: entries.firstOrNull { it.tag.isNotEmpty() && normalized.startsWith(it.tag, ignoreCase = true) }
                ?: SYSTEM
        }
    }
}

object AppLocale {
    private const val PREFS = "github_widget_prefs"
    private const val KEY_LANGUAGE = "app_language"

    fun getLanguageTag(context: Context): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val mgr = context.getSystemService(LocaleManager::class.java)
            val appLocales = mgr?.applicationLocales
            if (appLocales != null && !appLocales.isEmpty) {
                return AppLanguage.fromTag(appLocales[0]?.toLanguageTag()).tag
            }
        }
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, "")
            .orEmpty()
        return AppLanguage.fromTag(saved).tag
    }

    fun setLanguageTag(context: Context, tag: String) {
        val normalized = AppLanguage.fromTag(tag).tag
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, normalized)
            .apply()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val mgr = context.getSystemService(LocaleManager::class.java)
            mgr?.applicationLocales = if (normalized.isEmpty()) {
                LocaleList.getEmptyLocaleList()
            } else {
                LocaleList.forLanguageTags(normalized)
            }
        }
    }

    /**
     * Synchronizes the persisted preference with Android 13+ per-app [LocaleManager]
     * state (for example when the user changes app language in Android System Settings).
     */
    fun syncFromSystem(context: Context, localeListOverride: LocaleList? = null): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val locales = localeListOverride
                ?: context.getSystemService(LocaleManager::class.java)?.applicationLocales
            if (locales != null) {
                val resolved = if (locales.isEmpty) "" else AppLanguage.fromTag(locales[0]?.toLanguageTag()).tag
                context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_LANGUAGE, resolved)
                    .apply()
                return resolved
            }
        }
        return getLanguageTag(context)
    }

    /**
     * Returns a [Context] configured with the user's chosen language, or
     * [context] unchanged when set to system default.
     */
    fun wrap(context: Context): Context {
        val tag = getLanguageTag(context)
        if (tag.isEmpty()) return context
        val locale = Locale.forLanguageTag(tag)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        config.setLocales(LocaleList(locale))
        return context.createConfigurationContext(config)
    }

    fun activeLocale(context: Context): Locale {
        val tag = getLanguageTag(context)
        return if (tag.isEmpty()) {
            context.resources.configuration.locales[0] ?: Locale.getDefault()
        } else {
            Locale.forLanguageTag(tag)
        }
    }
}
