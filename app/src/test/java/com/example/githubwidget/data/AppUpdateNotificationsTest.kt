package com.example.githubwidget.data

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdateNotificationsTest {
    private lateinit var context: Application
    private lateinit var manager: NotificationManager

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        manager = context.getSystemService(NotificationManager::class.java)
        context.getSharedPreferences("app_update_notifications", Context.MODE_PRIVATE).edit().clear().commit()
        shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(manager).setNotificationsEnabled(true)
        manager.cancelAll()
    }

    private fun releaseJson(
        tag: String = "v2.0.0",
        draft: Boolean = false,
        prerelease: Boolean = false,
        htmlUrl: String = "https://github.com/mrduhlol/github-widget/releases/tag/$tag",
        assets: JSONArray = JSONArray(),
    ) = JSONObject().apply {
        put("tag_name", tag)
        put("draft", draft)
        put("prerelease", prerelease)
        put("html_url", htmlUrl)
        put("assets", assets)
    }

    private fun info(version: String = "2.0.0") = AppUpdateInfo(
        latestVersion = version,
        downloadUrl = "https://github.com/mrduhlol/github-widget/releases/tag/v$version",
        pageUrl = "https://github.com/mrduhlol/github-widget/releases/tag/v$version",
        notes = null,
    )

    @Test
    fun parseReleaseReturnsNewerStableReleaseAndRejectsInvalidStates() {
        val newer = AppUpdate.parseRelease(releaseJson(tag = "v2.0.0"), "1.9.0")
        assertNotNull(newer)
        assertEquals("2.0.0", newer?.latestVersion)
        assertEquals("https://github.com/mrduhlol/github-widget/releases/tag/v2.0.0", newer?.pageUrl)

        assertNull(AppUpdate.parseRelease(releaseJson(tag = "v1.9.0"), "1.9.0"))
        assertNull(AppUpdate.parseRelease(releaseJson(tag = "v1.8.0"), "1.9.0"))
        assertNull(AppUpdate.parseRelease(releaseJson(tag = "v2.0.0", draft = true), "1.9.0"))
        assertNull(AppUpdate.parseRelease(releaseJson(tag = "v2.0.0", prerelease = true), "1.9.0"))
        assertNull(AppUpdate.parseRelease(releaseJson(tag = "v2.0.0-beta.1"), "1.9.0"))
    }

    @Test(expected = IllegalStateException::class)
    fun parseReleaseRejectsMissingStatusFields() {
        val json = JSONObject().put("tag_name", "v2.0.0")
        AppUpdate.parseRelease(json, "1.9.0")
    }

    @Test(expected = IllegalStateException::class)
    fun parseReleaseRejectsUntrustedReleaseUrl() {
        val json = releaseJson(tag = "v2.0.0", htmlUrl = "https://evil.example/releases/tag/v2.0.0")
        AppUpdate.parseRelease(json, "1.9.0")
    }

    @Test
    fun checkDoesNothingWhenDisabledOrWithoutPermission() = runBlocking {
        var calls = 0
        assertTrue(AppUpdateNotifications.check(context, installed = "1.0.0", now = 1_000L) {
            calls++
            Result.success(info("2.0.0"))
        })
        assertEquals(0, calls)
        assertTrue(shadowOf(manager).allNotifications.isEmpty())

        context.getSharedPreferences("app_update_notifications", Context.MODE_PRIVATE)
            .edit().putBoolean("enabled", true).commit()
        shadowOf(context).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        assertTrue(AppUpdateNotifications.check(context, installed = "1.0.0", now = 2_000L) {
            calls++
            Result.success(info("2.0.0"))
        })
        assertEquals(0, calls)
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }

    @Test
    fun checkNotifiesOnceAndDedupesPerVersion() = runBlocking {
        context.getSharedPreferences("app_update_notifications", Context.MODE_PRIVATE)
            .edit().putBoolean("enabled", true).commit()

        val first = AppUpdateNotifications.check(context, installed = "1.0.0", now = 10_000L) {
            Result.success(info("2.0.0"))
        }
        assertTrue(first)
        assertEquals(1, shadowOf(manager).allNotifications.size)
        val notification = shadowOf(manager).allNotifications.single()
        assertEquals(
            "https://github.com/mrduhlol/github-widget/releases/tag/v2.0.0",
            shadowOf(notification.contentIntent).savedIntent.dataString,
        )

        manager.cancelAll()
        // Within throttle interval: no new notification or fetch
        val withinThrottle = AppUpdateNotifications.check(context, installed = "1.0.0", now = 20_000L) {
            error("Should be throttled")
        }
        assertTrue(withinThrottle)
        assertTrue(shadowOf(manager).allNotifications.isEmpty())

        // After throttle interval with same version: still deduped
        val sameVersion = AppUpdateNotifications.check(context, installed = "1.0.0", now = 10_000L + 2 * 3_600_000L) {
            Result.success(info("2.0.0"))
        }
        assertTrue(sameVersion)
        assertTrue(shadowOf(manager).allNotifications.isEmpty())

        // Newer version supersedes previous notification
        val newerVersion = AppUpdateNotifications.check(context, installed = "1.0.0", now = 10_000L + 4 * 3_600_000L) {
            Result.success(info("2.1.0"))
        }
        assertTrue(newerVersion)
        assertEquals(1, shadowOf(manager).allNotifications.size)
    }

    @Test
    fun checkReturnsFalseOnNetworkFailureAndDoesNotNotify() = runBlocking {
        context.getSharedPreferences("app_update_notifications", Context.MODE_PRIVATE)
            .edit().putBoolean("enabled", true).commit()

        val ok = AppUpdateNotifications.check(context, installed = "1.0.0", now = 10_000L) {
            Result.failure(RuntimeException("offline"))
        }
        assertFalse(ok)
        assertTrue(shadowOf(manager).allNotifications.isEmpty())
    }
}
