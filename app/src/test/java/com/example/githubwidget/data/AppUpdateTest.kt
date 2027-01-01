package com.example.githubwidget.data

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.URI

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdateTest {
    @Test
    fun stableReleaseSupersedesPrereleasesOfTheSameVersion() {
        assertTrue(AppUpdate.isNewer("3.8", "3.8-beta1"))
        assertFalse(AppUpdate.isNewer("3.8-beta1", "3.8"))
        assertFalse(AppUpdate.isNewer("3.8-1", "3.8"))
        assertTrue(AppUpdate.isNewer("3.8.0", "3.8-1"))
    }

    @Test
    fun comparesVersionCoreBeforePrereleaseIdentifiers() {
        assertTrue(AppUpdate.isNewer("3.9-beta1", "3.8"))
        assertFalse(AppUpdate.isNewer("3.8", "3.9-beta1"))
        assertTrue(AppUpdate.isNewer("3.2147483648", "3.2147483647"))
    }

    @Test
    fun comparesPrereleaseIdentifiersByTypeAndPosition() {
        assertTrue(AppUpdate.isNewer("3.8-rc1", "3.8-beta1"))
        assertFalse(AppUpdate.isNewer("3.8-beta1", "3.8-rc1"))
        assertTrue(AppUpdate.isNewer("3.8-beta", "3.8-10"))
        assertTrue(AppUpdate.isNewer("3.8-beta.10", "3.8-beta.2"))
        assertTrue(AppUpdate.isNewer("3.8-beta.1", "3.8-beta"))
        assertFalse(AppUpdate.isNewer("3.8-beta.1+new", "3.8.0-beta.1+old"))
    }

    @Test
    fun malformedTagsDoNotTriggerUpdates() {
        assertFalse(AppUpdate.isNewer("4.0-", "3.8"))
        assertFalse(AppUpdate.isNewer("4.0-beta..1", "3.8"))
        assertFalse(AppUpdate.isNewer("4.0", "unknown"))
    }

    @Test
    fun buildMetadataDoesNotChangeVersionPrecedence() {
        assertFalse(AppUpdate.isNewer("v3.8.0+42", "3.8.0"))
        assertFalse(AppUpdate.isNewer("3.8.0+build.42", "3.8.0+build.7"))
        assertTrue(AppUpdate.isNewer("v3.9.0", "3.8.0+42"))
    }

    @Test
    fun parseReleaseEnforcesStableOfficialGitHubMetadata() {
        val asset = JSONObject().put(
            "browser_download_url",
            "https://github.com/mrduhlol/github-widget/releases/download/v4.0.0/gh-widgets.apk",
        )
        val valid = JSONObject()
            .put("tag_name", "v4.0.0")
            .put("draft", false)
            .put("prerelease", false)
            .put("html_url", "https://github.com/mrduhlol/github-widget/releases/tag/v4.0.0")
            .put("assets", JSONArray().put(asset))
        val parsed = AppUpdate.parseRelease(valid, "3.28")
        assertNotNull(parsed)
        assertEquals("4.0.0", parsed?.latestVersion)
        assertEquals(asset.getString("browser_download_url"), parsed?.downloadUrl)

        assertNull(AppUpdate.parseRelease(JSONObject(valid.toString()).put("draft", true), "3.28"))
        assertNull(AppUpdate.parseRelease(JSONObject(valid.toString()).put("prerelease", true), "3.28"))
        assertNull(AppUpdate.parseRelease(JSONObject(valid.toString()).put("tag_name", "v4.0.0-beta.1"), "3.28"))
    }

    @Test
    fun downloadUriAllowlistBlocksCleartextAndUntrustedHosts() {
        assertTrue(AppUpdate.isAllowedDownloadUri(URI("https://github.com/mrduhlol/github-widget/releases/download/v4.0.0/gh-widgets.apk")))
        assertTrue(AppUpdate.isAllowedDownloadUri(URI("https://objects.githubusercontent.com/github-production-release-asset/123")))
        assertTrue(AppUpdate.isAllowedDownloadUri(URI("https://release-assets.githubusercontent.com/123")))
        assertFalse(AppUpdate.isAllowedDownloadUri(URI("http://github.com/mrduhlol/github-widget/releases/download/v4.0.0/gh-widgets.apk")))
        assertFalse(AppUpdate.isAllowedDownloadUri(URI("https://evil.example/gh-widgets.apk")))
        assertFalse(AppUpdate.isAllowedDownloadUri(URI("https://user:pass@github.com/a.apk")))
        assertFalse(AppUpdate.isAllowedDownloadUri(URI("https://github.com:8443/a.apk")))
    }

    @Test
    fun officialReleaseAssetUriRequiresExactRepoDownloadPath() {
        assertTrue(AppUpdate.isOfficialReleaseAssetUri(URI("https://github.com/mrduhlol/github-widget/releases/download/v4.0.0/gh-widgets.apk")))
        assertFalse(AppUpdate.isOfficialReleaseAssetUri(URI("https://github.com/other/repo/releases/download/v4.0.0/gh-widgets.apk")))
        assertFalse(AppUpdate.isOfficialReleaseAssetUri(URI("https://github.com/mrduhlol/github-widget/releases/tag/v4.0.0")))
        assertFalse(AppUpdate.isOfficialReleaseAssetUri(URI("https://objects.githubusercontent.com/gh-widgets.apk")))
        assertFalse(AppUpdate.isOfficialReleaseAssetUri(URI("https://github.com/mrduhlol/github-widget/releases/download/v4.0.0/gh-widgets.apk?token=1")))
    }

    @Test
    fun verifyDownloadMetadataRejectsHtmlEmptyTruncatedAndDigestMismatch() {
        val zip = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
        val html = "<!do".toByteArray()
        val digest = "a".repeat(64)
        assertEquals(digest, AppUpdate.parseSha256Digest("sha256:$digest"))
        assertNull(AppUpdate.parseSha256Digest("md5:1234"))
        assertNull(AppUpdate.parseSha256Digest("sha256:short"))

        assertNull(AppUpdate.verifyDownloadMetadata("application/vnd.android.package-archive", 100L, 100L, zip, digest, digest))
        assertNotNull(AppUpdate.verifyDownloadMetadata("text/html; charset=utf-8", 100L, 100L, html, null, digest))
        assertNotNull(AppUpdate.verifyDownloadMetadata("application/octet-stream", 100L, 0L, ByteArray(0), null, digest))
        assertNotNull(AppUpdate.verifyDownloadMetadata("application/octet-stream", 100L, 50L, zip, null, digest))
        assertNotNull(AppUpdate.verifyDownloadMetadata("application/octet-stream", 100L, 100L, html, null, digest))
        assertNotNull(AppUpdate.verifyDownloadMetadata("application/octet-stream", 100L, 100L, zip, digest, "b".repeat(64)))
    }

    @Test
    fun verifyArchiveMetadataChecksPackageVersionCodeVersionNameAndCerts() {
        val certs = setOf("a".repeat(64))
        assertNull(
            AppUpdate.verifyArchiveMetadata(
                archivePackageName = "com.example.githubwidget",
                expectedPackageName = "com.example.githubwidget",
                archiveVersionCode = 54L,
                installedVersionCode = 53L,
                archiveVersionName = "3.29",
                expectedVersion = "3.29.0",
                archiveCerts = certs,
                installedCerts = certs,
            )
        )
        assertNotNull(
            AppUpdate.verifyArchiveMetadata(
                "com.evil.other", "com.example.githubwidget", 54L, 53L, "3.29", "3.29", certs, certs,
            )
        )
        assertNotNull(
            AppUpdate.verifyArchiveMetadata(
                "com.example.githubwidget", "com.example.githubwidget", 53L, 53L, "3.29", "3.29", certs, certs,
            )
        )
        assertNotNull(
            AppUpdate.verifyArchiveMetadata(
                "com.example.githubwidget", "com.example.githubwidget", 54L, 53L, "3.28", "3.29", certs, certs,
            )
        )
        assertNotNull(
            AppUpdate.verifyArchiveMetadata(
                "com.example.githubwidget", "com.example.githubwidget", 54L, 53L, "3.29", "3.29", setOf("b".repeat(64)), certs,
            )
        )
        assertNotNull(
            AppUpdate.verifyArchiveMetadata(
                "com.example.githubwidget", "com.example.githubwidget", 54L, 53L, "3.29", "3.29", emptySet(), certs,
            )
        )
    }
}
