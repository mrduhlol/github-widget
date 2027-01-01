package com.example.githubwidget.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest

/** Info about a newer release on GitHub, if one exists. */
data class AppUpdateInfo(
    val latestVersion: String,
    val downloadUrl: String,
    val pageUrl: String,
    val notes: String?,
    val expectedSha256: String? = null,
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
            parseRelease(JSONObject(body), current)
        }.onFailure {
            if (it is CancellationException) throw it
        }
    }

    internal fun parseRelease(root: JSONObject, current: String): AppUpdateInfo? {
        check(root.opt("draft") is Boolean && root.opt("prerelease") is Boolean) {
            "Release status is unavailable"
        }
        if (root.getBoolean("draft") || root.getBoolean("prerelease")) return null
        val tag = (root.opt("tag_name") as? String)?.trim()
            ?: error("Release version is unavailable")
        val latest = checkNotNull(parseVersion(tag)) { "Release version is invalid" }
        val installed = checkNotNull(parseVersion(current)) { "Installed version is invalid" }
        if (latest.preRelease.isNotEmpty() || compareVersions(latest, installed) <= 0) return null
        val page = checkNotNull(githubUrl(root.optString("html_url"))?.takeIf {
            it.path == "/mrduhlol/github-widget/releases/tag/$tag" && it.query == null && it.fragment == null
        }) { "Release page is invalid" }
        val asset = findApkAsset(root, tag)
        return AppUpdateInfo(
            latestVersion = tag.trimStart('v', 'V'),
            downloadUrl = asset?.first ?: page.toString(),
            pageUrl = page.toString(),
            notes = (root.opt("body") as? String)?.takeIf { it.isNotBlank() },
            expectedSha256 = asset?.second,
        )
    }

    fun currentVersion(context: Context): String? = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull()

    // ---------------------------------------------------------- auto-check state

    private const val PREFS = "app_update_prefs"
    private const val KEY_LAST_CHECK = "last_check_at"
    private const val KEY_PROMPTED = "prompted_version"
    private const val CHECK_INTERVAL_MS = 5 * 60 * 1000L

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

    private const val MAX_APK_BYTES = 100L * 1024 * 1024
    private const val MAX_REDIRECTS = 5
    private val ALLOWED_DOWNLOAD_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com",
    )

    internal fun isAllowedDownloadUri(uri: URI?): Boolean {
        val u = uri ?: return false
        return u.scheme.equals("https", ignoreCase = true) &&
            u.rawUserInfo == null &&
            (u.port == -1 || u.port == 443) &&
            u.host?.lowercase() in ALLOWED_DOWNLOAD_HOSTS
    }

    private val downloadLock = Mutex()
    private val OFFICIAL_ASSET_PATH = Regex("""^/mrduhlol/github-widget/releases/download/[^/]+/.+\.apk$""", RegexOption.IGNORE_CASE)
    private val SHA256_DIGEST = Regex("""^sha256:([0-9a-fA-F]{64})$""")
    private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)

    internal fun isOfficialReleaseAssetUri(uri: URI?): Boolean {
        val u = uri ?: return false
        return u.scheme.equals("https", ignoreCase = true) &&
            u.host.equals("github.com", ignoreCase = true) &&
            (u.port == -1 || u.port == 443) &&
            u.rawUserInfo == null &&
            u.query == null &&
            u.fragment == null &&
            OFFICIAL_ASSET_PATH.matches(u.path.orEmpty())
    }

    internal fun parseSha256Digest(raw: String?): String? =
        raw?.trim()?.let { SHA256_DIGEST.matchEntire(it)?.groupValues?.get(1)?.lowercase() }

    internal fun verifyDownloadMetadata(
        contentType: String?,
        contentLength: Long,
        downloadedBytes: Long,
        headerBytes: ByteArray,
        expectedSha256: String?,
        actualSha256: String,
    ): String? {
        if (contentType != null && contentType.startsWith("text/html", ignoreCase = true)) {
            return "Downloaded file is HTML, not an APK"
        }
        if (downloadedBytes <= 0L) return "Downloaded APK is empty"
        if (contentLength > 0L && downloadedBytes != contentLength) return "Downloaded APK is incomplete"
        if (headerBytes.size < 4 || !headerBytes.copyOfRange(0, 4).contentEquals(ZIP_MAGIC)) {
            return "Downloaded file is not a valid APK archive"
        }
        if (expectedSha256 != null) {
            val expected = expectedSha256.lowercase().toByteArray(Charsets.US_ASCII)
            val actual = actualSha256.lowercase().toByteArray(Charsets.US_ASCII)
            if (!MessageDigest.isEqual(expected, actual)) {
                return "Downloaded APK failed SHA-256 verification"
            }
        }
        return null
    }

    internal fun versionIdentity(raw: String): String? {
        val version = parseVersion(raw) ?: return null
        val core = version.core.dropLastWhile { it == BigInteger.ZERO }.ifEmpty { listOf(BigInteger.ZERO) }
        return core.joinToString(".") + version.preRelease.joinToString(".", prefix = if (version.preRelease.isEmpty()) "" else "-")
    }

    internal fun verifyArchiveMetadata(
        archivePackageName: String?,
        expectedPackageName: String,
        archiveVersionCode: Long,
        installedVersionCode: Long,
        archiveVersionName: String?,
        expectedVersion: String,
        archiveCerts: Set<String>,
        installedCerts: Set<String>,
    ): String? {
        if (archivePackageName != expectedPackageName) {
            return "Downloaded package does not match this app"
        }
        if (archiveVersionCode <= installedVersionCode) {
            return "Downloaded APK is not newer than the installed version"
        }
        val expectedId = versionIdentity(expectedVersion)
        val archiveId = archiveVersionName?.let(::versionIdentity)
        if (expectedId == null || archiveId == null || archiveId != expectedId) {
            return "Downloaded APK version does not match the selected release"
        }
        if (archiveCerts.isEmpty() || archiveCerts != installedCerts) {
            return "Update signing key differs; install from the official GitHub Releases page"
        }
        return null
    }

    /** Downloads the release APK into cacheDir/updates, verifies it, and launches the installer. */
    suspend fun downloadAndInstall(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (Float?) -> Unit = {},
    ): Result<Unit> = withContext(Dispatchers.IO) {
        downloadLock.withLock {
            runCatching {
                val initialUri = GitHubApi.httpsUri(info.downloadUrl)
                val startUri = checkNotNull(initialUri?.takeIf {
                    isOfficialReleaseAssetUri(it) && info.downloadUrl != info.pageUrl
                }) {
                    "Release APK URL is invalid"
                }
                val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                val target = File.createTempFile("gh-widgets-", ".apk", dir)

                var currentUri: URI = startUri
                var conn: HttpURLConnection? = null
                try {
                    // Follow up to MAX_REDIRECTS hops, validating HTTPS + allowlisted GitHub hosts each hop.
                    for (hop in 0..MAX_REDIRECTS) {
                        val c = (URL(currentUri.toString()).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 15_000
                            readTimeout = 30_000
                            instanceFollowRedirects = false
                            setRequestProperty("User-Agent", "gh-widgets-android/3")
                        }
                        val code = c.responseCode
                        if (code in 300..399) {
                            val location = c.getHeaderField("Location")
                            c.disconnect()
                            check(hop < MAX_REDIRECTS) { "Too many redirects" }
                            check(!location.isNullOrBlank()) { "Redirect missing Location header" }
                            val next = GitHubApi.httpsUri(currentUri.resolve(location).toString())
                            check(next != null && isAllowedDownloadUri(next)) { "Disallowed redirect target" }
                            currentUri = next
                        } else {
                            conn = c
                            break
                        }
                    }
                    val active = checkNotNull(conn) { "Too many redirects" }
                    if (active.responseCode !in 200..299) throw FetchError.Server(active.responseCode)
                    val total = active.contentLengthLong
                    check(total <= MAX_APK_BYTES) { "APK exceeds maximum allowed size" }
                    val digest = MessageDigest.getInstance("SHA-256")
                    val header = ByteArray(4)
                    var headerCount = 0
                    var downloaded = 0L
                    onProgress(if (total > 0L) 0f else null)
                    active.inputStream.use { input ->
                        target.outputStream().use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val read = input.read(buffer)
                                if (read <= 0) break
                                downloaded += read
                                check(downloaded <= MAX_APK_BYTES) { "APK exceeds maximum allowed size" }
                                if (headerCount < 4) {
                                    val take = minOf(4 - headerCount, read)
                                    System.arraycopy(buffer, 0, header, headerCount, take)
                                    headerCount += take
                                }
                                digest.update(buffer, 0, read)
                                output.write(buffer, 0, read)
                                if (total > 0L) {
                                    onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                    val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
                    val problem = verifyDownloadMetadata(
                        contentType = active.contentType,
                        contentLength = total,
                        downloadedBytes = downloaded,
                        headerBytes = header.copyOf(headerCount),
                        expectedSha256 = info.expectedSha256,
                        actualSha256 = actualSha256,
                    )
                    check(problem == null) { problem!! }
                    verifyArchive(context, target, info.latestVersion)
                } catch (e: Throwable) {
                    target.delete()
                    throw e
                } finally {
                    conn?.disconnect()
                }

                withContext(Dispatchers.Main) {
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(intent)
                }
            }.onFailure {
                if (it is CancellationException) throw it
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyArchive(context: Context, file: File, expectedVersion: String) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val archive = checkNotNull(pm.getPackageArchiveInfo(file.absolutePath, flags)) {
            "Downloaded file is not a valid Android package"
        }
        val installed = pm.getPackageInfo(context.packageName, flags)
        val archiveCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) archive.longVersionCode else archive.versionCode.toLong()
        val installedCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) installed.longVersionCode else installed.versionCode.toLong()
        val problem = verifyArchiveMetadata(
            archivePackageName = archive.packageName,
            expectedPackageName = context.packageName,
            archiveVersionCode = archiveCode,
            installedVersionCode = installedCode,
            archiveVersionName = archive.versionName,
            expectedVersion = expectedVersion,
            archiveCerts = certDigests(archive),
            installedCerts = certDigests(installed),
        )
        check(problem == null) { problem!! }
    }

    @Suppress("DEPRECATION")
    private fun certDigests(info: android.content.pm.PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        } ?: return emptySet()
        return sigs.map { sig ->
            MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
                .joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    /** Prefers a direct .apk asset from GitHub (with optional SHA-256 digest); falls back to the release page. */
    private fun findApkAsset(root: JSONObject, tag: String): Pair<String, String?>? {
        val assets = root.optJSONArray("assets") ?: return null
        val prefix = "/mrduhlol/github-widget/releases/download/$tag/"
        for (i in 0 until assets.length()) {
            val obj = assets.optJSONObject(i) ?: continue
            val url = obj.optString("browser_download_url")
            val uri = githubUrl(url) ?: continue
            if (uri.path.startsWith(prefix) && uri.path.endsWith(".apk", ignoreCase = true) &&
                uri.query == null && uri.fragment == null
            ) {
                return uri.toString() to parseSha256Digest(obj.opt("digest") as? String)
            }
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
