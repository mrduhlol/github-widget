package com.example.githubwidget.data

import androidx.test.core.app.ApplicationProvider
import com.example.githubwidget.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppLocaleTest {

    @Test
    fun fromTagResolvesSupportedLanguages() {
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(""))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromTag("es"))
        assertEquals(AppLanguage.SPANISH, AppLanguage.fromTag("es-MX"))
        assertEquals(AppLanguage.CHINESE_SIMPLIFIED, AppLanguage.fromTag("zh-CN"))
        assertEquals(AppLanguage.CHINESE_SIMPLIFIED, AppLanguage.fromTag("zh_CN"))
        assertEquals(AppLanguage.PORTUGUESE_BRAZIL, AppLanguage.fromTag("pt-BR"))
        assertEquals(AppLanguage.HINDI, AppLanguage.fromTag("hi"))
        assertEquals(AppLanguage.JAPANESE, AppLanguage.fromTag("ja"))
    }

    @Test
    fun wrapAppliesSelectedLocaleToResources() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()

        AppLocale.setLanguageTag(context, "es")
        assertEquals("es", AppLocale.getLanguageTag(context))
        val esContext = AppLocale.wrap(context)
        assertEquals("Ajustes", esContext.getString(R.string.tab_settings))

        AppLocale.setLanguageTag(context, "ja")
        val jaContext = AppLocale.wrap(context)
        assertEquals("設定", jaContext.getString(R.string.tab_settings))

        AppLocale.setLanguageTag(context, "zh-CN")
        val zhContext = AppLocale.wrap(context)
        assertEquals("设置", zhContext.getString(R.string.tab_settings))

        AppLocale.setLanguageTag(context, "")
        assertEquals("", AppLocale.getLanguageTag(context))
    }
}
