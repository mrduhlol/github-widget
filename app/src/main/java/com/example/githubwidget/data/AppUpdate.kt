package com.example.githubwidget.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.URL

/** Info about a newer release on GitHub, if one exists. */
data class AppUpdateInfo(
    val latestVersion: String,
    val downloadUrl: String,
    val pageUrl: String,
    val notes: String?,
)

/**
 * Checks GitHub Releases for a newer APK. Same networking style as [GitHubApi]:
 * plain HttpURLConnection, no new dependencies. The app is sideloaded from
 * GitHub Releases (not the Play Store), so Play's in-app updates don't apply —
 * instead we link the user to the new APK.
 */
object AppUpdate {

    private const val API_URL = "https://api.github.com/repos/mrduhlol/github-widget/releases/latest"

    suspend fun check(context: Context): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val current = checkNotNull(currentVersion(context)) { "Installed version is unavailable" }
            val conn = (URL(API_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 12_000
                setRequestProperty("User-Agent", "gh-widgets-android/3")
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            val body = try {
                if (conn.responseCode !in 200..299) throw FetchError.Server(conn.responseCode)
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
            val root = JSONObject(body)
            val latest = root.getString("tag_name").trim()
            check(latest.isNotBlank()) { "Release version is unavailable" }
            if (!isNewer(latest, current)) return@runCatching null
            val pageUrl = githubUrl(root.optString("html_url"))?.toString()
                ?: "https://github.com/mrduhlol/github-widget/releases/latest"
            AppUpdateInfo(
                latestVersion = latest.trimStart('v', 'V'),
                downloadUrl = apkUrl(root) ?: pageUrl,
                pageUrl = pageUrl,
                notes = root.optString("body").takeIf { it.isNotBlank() },
            )
        }
    }

    fun currentVersion(context: Context): String? = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull()

    // ---------------------------------------------------------- auto-check state

    private const val PREFS = "app_update_prefs"
    private const val KEY_LAST_CHECK = "last_check_at"
    private const val KEY_PROMPTED = "prompted_version"
    private const val CHECK_INTERVAL_MS = 24 * 60 * 60 * 1000L

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** True when enough time passed since the last auto-check (manual checks ignore this). */
    fun shouldAutoCheck(context: Context, now: Long = System.currentTimeMillis()): Boolean =
        now - prefs(context).getLong(KEY_LAST_CHECK, 0L) >= CHECK_INTERVAL_MS

    fun markChecked(context: Context, now: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_LAST_CHECK, now).apply()
    }

    /** True if the auto dialog was already shown/dismissed for this version. */
    fun wasPrompted(context: Context, version: String): Boolean =
        prefs(context).getString(KEY_PROMPTED, null) == version

    fun markPrompted(context: Context, version: String) {
        prefs(context).edit().putString(KEY_PROMPTED, version).apply()
    }

    /** Prefers a direct .apk asset from GitHub; falls back to the release page. */
    private fun apkUrl(root: JSONObject): String? {
        val assets = root.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val url = assets.optJSONObject(i)?.optString("browser_download_url").orEmpty()
            val uri = githubUrl(url) ?: continue
            if (uri.path.endsWith(".apk", ignoreCase = true)) return uri.toString()
        }
        return null
    }

    private fun githubUrl(raw: String) = GitHubApi.httpsUri(raw)?.takeIf {
        it.host.equals("github.com", ignoreCase = true) && (it.port == -1 || it.port == 443)
    }

    /** True when [latestRaw] has higher version precedence than [currentRaw]. */
    fun isNewer(latestRaw: String, currentRaw: String): Boolean {
        val latest = parseVersion(latestRaw) ?: return false
        val current = parseVersion(currentRaw) ?: return false
        return compareVersions(latest, current) > 0
    }

    private val versionPattern = Regex(
        """[vV]?([0-9]+(?:\.[0-9]+)*)(?:-([0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*))?(?:\+[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?"""
    )

    private data class Version(val core: List<BigInteger>, val preRelease: List<String>)

    private fun parseVersion(raw: String): Version? {
        val match = versionPattern.matchEntire(raw.trim()) ?: return null
        val core = match.groupValues[1].split('.').map { it.toBigInteger() }
        val preRelease = match.groups[2]?.value?.split('.').orEmpty()
        return Version(core, preRelease)
    }

    private fun compareVersions(a: Version, b: Version): Int {
        for (i in 0 until maxOf(a.core.size, b.core.size)) {
            val comparison = a.core.getOrElse(i) { BigInteger.ZERO }
                .compareTo(b.core.getOrElse(i) { BigInteger.ZERO })
            if (comparison != 0) return comparison
        }
        if (a.preRelease.isEmpty() || b.preRelease.isEmpty()) {
            return a.preRelease.isEmpty().compareTo(b.preRelease.isEmpty())
        }
        for ((left, right) in a.preRelease.zip(b.preRelease)) {
            val x = left.takeIf { it.all(Char::isDigit) }?.toBigInteger()
            val y = right.takeIf { it.all(Char::isDigit) }?.toBigInteger()
            val comparison = when {
                x != null && y != null -> x.compareTo(y)
                x != null -> -1
                y != null -> 1
                else -> left.compareTo(right)
            }
            if (comparison != 0) return comparison
        }
        return a.preRelease.size.compareTo(b.preRelease.size)
    }
}
