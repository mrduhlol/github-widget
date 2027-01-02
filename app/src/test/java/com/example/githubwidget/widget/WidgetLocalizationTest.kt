package com.example.githubwidget.widget

import android.app.LocaleManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.LocaleList
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.test.core.app.ApplicationProvider
import com.example.githubwidget.ContributionWidgetProvider
import com.example.githubwidget.R
import com.example.githubwidget.StreakWidgetProvider
import com.example.githubwidget.data.AppLanguage
import com.example.githubwidget.data.AppLocale
import com.example.githubwidget.data.Contributions
import com.example.githubwidget.data.Day
import com.example.githubwidget.data.Profile
import com.example.githubwidget.data.ProfileLink
import com.example.githubwidget.data.ReviewInboxState
import com.example.githubwidget.data.ReviewRequest
import com.example.githubwidget.data.ReviewResults
import com.example.githubwidget.data.SampleData
import com.example.githubwidget.data.UserData
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.design.WidgetLayout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetLocalizationTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @After
    fun resetLocale() {
        AppLocale.setLanguageTag(context, "")
    }

    private fun sampleUser(today: LocalDate): UserData = UserData(
        Contributions(
            "octocat",
            1234,
            listOf(
                Day(today.minusDays(2), 5, 2),
                Day(today.minusDays(1), 4, 2),
                Day(today, 3, 2),
            ),
        ),
        Profile(
            "octocat",
            "The Octocat",
            "",
            followers = 120,
            following = 42,
            website = "https://example.com",
            socialLinks = listOf(ProfileLink("X", "https://x.com/octocat")),
            publicRepos = 28,
        ),
        fetchedAt = Instant.now().minusSeconds(180).toEpochMilli(),
    )

    private fun sampleInbox(): ReviewInboxState {
        val now = Instant.now()
        val req = ReviewRequest(
            title = "Fix layout",
            repository = "octocat/github-widget",
            number = "99",
            url = "https://github.com/octocat/github-widget/pull/99",
            excerpt = "Keep spacing compact.",
            author = "Maya",
            openedAt = now.minusSeconds(7_200),
        )
        return ReviewInboxState("octocat", ReviewResults(3, listOf(req), now.toEpochMilli()))
    }

    @Test
    fun allSupportedLocalesProvideDistinctWidgetStrings() {
        val nonSystem = AppLanguage.entries.filter { it != AppLanguage.SYSTEM }
        assertEquals(8, nonSystem.size)

        AppLocale.setLanguageTag(context, "en")
        val en = AppLocale.wrap(context)
        val enGoalHeader = en.getString(R.string.widget_goal_header)
        val enStreakEyebrow = en.getString(R.string.widget_streak_eyebrow)
        val enInboxHeader = en.getString(R.string.widget_pr_inbox_header)
        val enUpdatedJustNow = en.getString(R.string.widget_updated_just_now)

        for (lang in nonSystem) {
            AppLocale.setLanguageTag(context, lang.tag)
            val localized = AppLocale.wrap(context)
            assertTrue(localized.getString(R.string.widget_goal_header).isNotBlank())
            assertTrue(localized.getString(R.string.widget_streak_eyebrow).isNotBlank())
            assertTrue(localized.getString(R.string.widget_pr_inbox_header).isNotBlank())
            assertTrue(localized.getString(R.string.widget_review_next_header).isNotBlank())
            assertTrue(localized.getString(R.string.widget_review_queue_header).isNotBlank())
            assertTrue(WidgetRenderer.streakText(localized, 5).isNotBlank())
            assertTrue(WidgetRenderer.todayText(localized, 2).isNotBlank())
            assertTrue(WidgetRenderer.updatedAgo(localized, System.currentTimeMillis()).isNotBlank())
            assertTrue(ReviewCardPainter.example(localized).results!!.requests.all { it.title.isNotBlank() })

            if (lang != AppLanguage.ENGLISH) {
                assertNotEquals("${lang.tag} goal header", enGoalHeader, localized.getString(R.string.widget_goal_header))
                assertNotEquals("${lang.tag} streak eyebrow", enStreakEyebrow, localized.getString(R.string.widget_streak_eyebrow))
                assertNotEquals("${lang.tag} inbox header", enInboxHeader, localized.getString(R.string.widget_pr_inbox_header))
                assertNotEquals("${lang.tag} updated just now", enUpdatedJustNow, localized.getString(R.string.widget_updated_just_now))
            }
        }
    }

    @Test
    fun allWidgetLayoutsChangeRenderedPixelsAcrossLanguages() {
        val today = LocalDate.of(2026, 11, 18)
        val user = sampleUser(today)
        val inbox = sampleInbox()

        for (layout in WidgetLayout.entries) {
            val design = WidgetDesign(layout = layout, showMonths = true, weeklyGoal = 20)
            val width = 340f
            val height = if (layout == WidgetLayout.REVIEW_QUEUE) 220f else 170f

            AppLocale.setLanguageTag(context, "en")
            val enBmp = WidgetRenderer.render(
                context, design, user, null, width, height, dark = true,
                inbox = if (layout.isReviewWidget) inbox else null,
                today = today,
            )

            AppLocale.setLanguageTag(context, "ja")
            val jaBmp = WidgetRenderer.render(
                context, design, user, null, width, height, dark = true,
                inbox = if (layout.isReviewWidget) inbox else null,
                today = today,
            )

            AppLocale.setLanguageTag(context, "es")
            val esBmp = WidgetRenderer.render(
                context, design, user, null, width, height, dark = true,
                inbox = if (layout.isReviewWidget) inbox else null,
                today = today,
            )

            try {
                assertFalse("$layout must change rendered pixels between en and ja", enBmp.sameAs(jaBmp))
                assertFalse("$layout must change rendered pixels between en and es", enBmp.sameAs(esBmp))
            } finally {
                enBmp.recycle()
                jaBmp.recycle()
                esBmp.recycle()
            }
        }
    }

    @Test
    fun compactSizesRenderCleanlyInAllEightLanguagesIncludingDevanagariAndCjk() {
        val today = LocalDate.of(2026, 11, 18)
        val user = sampleUser(today)
        val inbox = sampleInbox()
        val compactSizes = listOf(110f to 60f, 170f to 90f, 170f to 170f)

        for (lang in AppLanguage.entries.filter { it != AppLanguage.SYSTEM }) {
            AppLocale.setLanguageTag(context, lang.tag)
            for (layout in WidgetLayout.entries) {
                val design = WidgetDesign(layout = layout, weeklyGoal = 10)
                for ((w, h) in compactSizes) {
                    val bmp = WidgetRenderer.render(
                        context, design, user, null, w, h, dark = true,
                        inbox = if (layout.isReviewWidget) inbox else null,
                        today = today,
                    )
                    try {
                        val pixels = IntArray(bmp.width * bmp.height)
                        bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                        assertTrue("${lang.tag}/$layout ${w}x$h must have visible pixels", pixels.any { Color.alpha(it) > 0 })
                    } finally {
                        bmp.recycle()
                    }
                }
            }
        }
    }

    @Test
    fun trackingIsDisabledForComplexAndCjkScripts() {
        assertTrue(WidgetStrings.supportsTracking("WEEKLY GOAL"))
        assertTrue(WidgetStrings.supportsTracking("META SEMANAL"))
        assertTrue(WidgetStrings.supportsTracking("SÉRIE"))
        assertFalse(WidgetStrings.supportsTracking("साप्ताहिक लक्ष्य"))
        assertFalse(WidgetStrings.supportsTracking("週間目標"))
        assertFalse(WidgetStrings.supportsTracking("每周目标"))
    }

    @Test
    fun dateFormattingAndAccessibilityFollowActiveLocale() {
        val monday = LocalDate.of(2026, 11, 16)
        val enRange = WidgetStrings.formatWeekRange(monday, Locale.ENGLISH)
        val jaRange = WidgetStrings.formatWeekRange(monday, Locale.JAPANESE)
        val deRange = WidgetStrings.formatWeekRange(monday, Locale.GERMAN)
        assertNotEquals(enRange, jaRange)
        assertNotEquals(enRange, deRange)

        val today = LocalDate.of(2026, 11, 18)
        val user = sampleUser(today)

        AppLocale.setLanguageTag(context, "de")
        val deAccess = FocusWidgetPainter.accessibilityText(context, WidgetDesign(layout = WidgetLayout.WEEKLY_GOAL), user, today)
        assertTrue("Expected German accessibility text, got: $deAccess", deAccess.contains("Beiträgen") || deAccess.contains("aktualisiert"))
        val deStreakCd = StreakWidgetPainter.snapshot(user, WidgetRenderer.Placeholder.NONE, today).description(context)
        assertTrue("Expected German streak cd, got: $deStreakCd", deStreakCd.contains("GitHub-Serie"))

        AppLocale.setLanguageTag(context, "pt-BR")
        val ptDock = FocusWidgetPainter.profileDock(86f, 226f, WidgetDesign(layout = WidgetLayout.PROFILE), user, context)
        assertEquals("Todas as conexões", ptDock.last().label)
    }

    @Test
    fun systemDefaultFollowsContextLocaleAndSyncClearsOverride() {
        AppLocale.setLanguageTag(context, "es")
        assertEquals("es", AppLocale.getLanguageTag(context))

        // Simulate Android 13+ System Settings resetting per-app language back to System default.
        context.getSystemService(LocaleManager::class.java)?.applicationLocales = LocaleList.getEmptyLocaleList()
        val cleared = AppLocale.syncFromSystem(context, LocaleList.getEmptyLocaleList())
        assertEquals("", cleared)
        assertEquals("", AppLocale.getLanguageTag(context))

        val frConfig = Configuration(context.resources.configuration).apply {
            setLocale(Locale.FRENCH)
            setLocales(LocaleList(Locale.FRENCH))
        }
        val frSystemContext = context.createConfigurationContext(frConfig)
        assertEquals(Locale.FRENCH.language, AppLocale.activeLocale(AppLocale.wrap(frSystemContext)).language)
        assertEquals("Série de 3 jours", WidgetRenderer.streakText(frSystemContext, 3))

        val deConfig = Configuration(context.resources.configuration).apply {
            setLocale(Locale.GERMAN)
            setLocales(LocaleList(Locale.GERMAN))
        }
        val deSystemContext = context.createConfigurationContext(deConfig)
        val frBmp = WidgetRenderer.render(frSystemContext, WidgetDesign(layout = WidgetLayout.STREAK), SampleData.userData, null, 340f, 170f, true)
        val deBmp = WidgetRenderer.render(deSystemContext, WidgetDesign(layout = WidgetLayout.STREAK), SampleData.userData, null, 340f, 170f, true)
        try {
            assertFalse("System default widgets must switch pixels with system locale", frBmp.sameAs(deBmp))
        } finally {
            frBmp.recycle()
            deBmp.recycle()
        }
    }

    @Test
    fun manifestRegistersLocaleReceiverAndUpdatesPlacedWidgets() {
        val pm = context.packageManager
        val localeReceivers = pm.queryBroadcastReceivers(Intent(Intent.ACTION_LOCALE_CHANGED), 0)
        assertTrue(
            "WidgetLocaleReceiver must handle ACTION_LOCALE_CHANGED",
            localeReceivers.any { it.activityInfo.name == WidgetLocaleReceiver::class.java.name },
        )
        val appLocaleReceivers = pm.queryBroadcastReceivers(Intent(Intent.ACTION_APPLICATION_LOCALE_CHANGED), 0)
        assertTrue(
            "WidgetLocaleReceiver must handle ACTION_APPLICATION_LOCALE_CHANGED",
            appLocaleReceivers.any { it.activityInfo.name == WidgetLocaleReceiver::class.java.name },
        )

        val mgr = AppWidgetManager.getInstance(context)
        val shadowMgr = Shadows.shadowOf(mgr)
        val contribId = shadowMgr.createWidget(ContributionWidgetProvider::class.java, R.layout.widget_root)
        val streakId = shadowMgr.createWidget(StreakWidgetProvider::class.java, R.layout.widget_root)
        val contribInfo = AppWidgetProviderInfo().apply {
            provider = ComponentName(context, ContributionWidgetProvider::class.java)
            minWidth = 300
            minHeight = 140
        }
        val streakInfo = AppWidgetProviderInfo().apply {
            provider = ComponentName(context, StreakWidgetProvider::class.java)
            minWidth = 300
            minHeight = 140
        }
        shadowMgr.addBoundWidget(contribId, contribInfo)
        shadowMgr.addBoundWidget(streakId, streakInfo)

        AppLocale.setLanguageTag(context, "es")
        WidgetLocaleReceiver.handleLocaleChange(context, syncPerAppLocale = false)

        val streakView = shadowMgr.getViewFor(streakId) as FrameLayout
        val image = streakView.findViewById<ImageView>(R.id.widget_image_light)
        assertTrue(
            "Expected Spanish contentDescription on placed streak widget, got: ${image.contentDescription}",
            image.contentDescription.toString().contains("Racha de GitHub"),
        )

        context.getSystemService(LocaleManager::class.java)?.applicationLocales = LocaleList.forLanguageTags("ja")
        WidgetLocaleReceiver.handleLocaleChange(
            context,
            syncPerAppLocale = true,
            localeListOverride = LocaleList.forLanguageTags("ja"),
        )
        val jaStreakView = shadowMgr.getViewFor(streakId) as FrameLayout
        val jaImage = jaStreakView.findViewById<ImageView>(R.id.widget_image_light)
        assertTrue(
            "Expected Japanese contentDescription after per-app locale change, got: ${jaImage.contentDescription}",
            jaImage.contentDescription.toString().contains("GitHub ストリーク"),
        )

        // Switching back to system default via Android 13+ per-app settings updates placed widgets too.
        context.getSystemService(LocaleManager::class.java)?.applicationLocales = LocaleList.getEmptyLocaleList()
        WidgetLocaleReceiver.handleLocaleChange(
            context,
            syncPerAppLocale = true,
            localeListOverride = LocaleList.getEmptyLocaleList(),
        )
        val sysStreakView = shadowMgr.getViewFor(streakId) as FrameLayout
        val sysImage = sysStreakView.findViewById<ImageView>(R.id.widget_image_light)
        assertTrue(
            "Expected default English contentDescription after resetting to system default, got: ${sysImage.contentDescription}",
            sysImage.contentDescription.toString().contains("GitHub streak"),
        )
    }
}
