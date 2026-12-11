package com.example.githubwidget.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Network access. No sign-in or token needed:
 *  - contributions: https://github-contributions-api.jogruber.de (public graph data)
 *  - profile:       https://api.github.com/users/<name> (name + avatar)
 *
 * All functions block — call them from Dispatchers.IO.
 */
object GitHubApi {

    private const val USER_AGENT = "gh-widgets-android/3"
    private const val MAX_AVATAR_BYTES = 2 * 1024 * 1024
    private const val MAX_AVATAR_DIMENSION = 512
    private const val MAX_AVATAR_REDIRECTS = 5

    private val profileLinkPrefix = Regex("""^(?:https?://)?(?:www\.)?github\.com/""", RegexOption.IGNORE_CASE)

    /** Accept a login, @handle, or the owner segment of a GitHub web link. */
    fun cleanUsername(raw: String): String {
        val input = raw.trim()
        val prefix = profileLinkPrefix.find(input) ?: return input.removePrefix("@")
        return input.substring(prefix.range.last + 1)
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
    }

    /** GitHub logins: letters, digits and single hyphens, max 39 chars. */
    fun isValidUsername(name: String): Boolean =
        name.length in 1..39 && name.matches(Regex("^[A-Za-z0-9](?:[A-Za-z0-9]|-(?=[A-Za-z0-9]))*$"))

    fun fetchContributions(username: String): Contributions {
        val body = get("https://github-contributions-api.jogruber.de/v4/${encode(username)}?y=last", username)
        return parseContributions(username, body)
    }

    internal fun parseContributions(
        username: String,
        body: String,
        today: LocalDate = LocalDate.now(ZoneOffset.UTC),
    ): Contributions {
        val root = try {
            JSONObject(body)
        } catch (_: JSONException) {
            throw FetchError.Server(200)
        }
        val total = root.optJSONObject("total")?.optInt("lastYear", 0) ?: 0
        val arr = root.optJSONArray("contributions") ?: throw FetchError.Server(200)
        val days = mutableMapOf<LocalDate, Day>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val date = runCatching { LocalDate.parse(o.getString("date")) }.getOrNull() ?: continue
            // The contribution calendar uses UTC dates.
            if (date.isAfter(today)) continue
            val count = o.optInt("count", -1).takeIf { it >= 0 } ?: continue
            if (date !in days) days[date] = Day(date, count, o.optInt("level", 0).coerceIn(0, 4))
        }
        if (days.isEmpty()) throw FetchError.Server(200)
        return Contributions(username, total, days.values.sortedBy { it.date })
    }

    /** Accept only web links before displaying or opening public profile metadata. */
    fun webUrl(raw: String?): String? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
        val candidate = if ("://" in value) value else "https://$value"
        val uri = runCatching { URI(candidate) }.getOrNull() ?: return null
        return candidate.takeIf { uri.scheme?.lowercase() in listOf("https", "http") && !uri.host.isNullOrBlank() && uri.userInfo == null }
    }

    internal fun twitterProfileUrl(username: String?): String? = username
        ?.takeIf { it != "null" && it.matches(Regex("[A-Za-z0-9_]{1,15}")) }
        ?.let { "https://x.com/$it" }

    fun fetchProfile(username: String): Profile {
        val o = JSONObject(get("https://api.github.com/users/${encode(username)}", username))
        val links = runCatching {
            val accounts = org.json.JSONArray(get("https://api.github.com/users/${encode(username)}/social_accounts", username))
            (0 until accounts.length()).mapNotNull { i ->
                val account = accounts.optJSONObject(i) ?: return@mapNotNull null
                webUrl(account.optString("url"))?.let { ProfileLink(account.optString("provider", "Social"), it) }
            }
        }.getOrDefault(emptyList()).toMutableList()
        twitterProfileUrl(o.optString("twitter_username"))?.let { url ->
            if (links.none { link -> link.url == url }) links.add(ProfileLink("X", url))
        }
        return Profile(
            login = o.optString("login", username),
            name = o.optString("name").takeIf { it.isNotBlank() && it != "null" },
            avatarUrl = o.optString("avatar_url", "https://github.com/${encode(username)}.png"),
            publicRepos = if (o.has("public_repos") && !o.isNull("public_repos")) o.optInt("public_repos").coerceAtLeast(0) else null,
            followers = if (o.has("followers") && !o.isNull("followers")) o.optInt("followers").coerceAtLeast(0) else null,
            following = if (o.has("following") && !o.isNull("following")) o.optInt("following").coerceAtLeast(0) else null,
            website = webUrl(o.optString("blog")),
            socialLinks = links.distinctBy { it.url }.take(8),
            fetchedAt = System.currentTimeMillis(),
        )
    }

    private fun reviewQuery(username: String) = "is:pr is:open review-requested:$username"

    fun reviewSearchUrl(username: String) =
        "https://github.com/search?type=pullrequests&q=${encode(reviewQuery(username))}"

    internal fun fetchReviewRequests(username: String): ReviewResults {
        require(isValidUsername(username))
        val query = encode(reviewQuery(username))
        val response = get("https://api.github.com/search/issues?q=$query&sort=created&order=asc&per_page=8",
            username, accept = "application/vnd.github.text+json")
        val json = JSONObject(response)
        if (json.optBoolean("incomplete_results")) throw FetchError.Server(200)
        return ReviewResults.fromJson(json, System.currentTimeMillis())
    }

    /** Downloads a square avatar; null on any failure (the UI falls back to initials). */
    fun fetchAvatar(avatarUrl: String, sizePx: Int = 160): Bitmap? {
        val uri = httpsUri(avatarUrl) ?: return null
        if (sizePx <= 0) return null
        val target = sizePx.coerceAtMost(MAX_AVATAR_DIMENSION)
        val sep = if (uri.rawQuery == null) '?' else '&'
        return try {
            var url = URI(uri.toString().substringBefore('#') + "${sep}s=$target")
            repeat(MAX_AVATAR_REDIRECTS + 1) { hop ->
                val conn = open(url.toString())
                try {
                    conn.instanceFollowRedirects = false
                    when (conn.responseCode) {
                        in 200..299 -> return decodeAvatar(conn, target)
                        301, 302, 303, 307, 308 -> {
                            if (hop == MAX_AVATAR_REDIRECTS) return null
                            val location = conn.getHeaderField("Location") ?: return null
                            url = httpsUri(url.resolve(location).toString()) ?: return null
                        }
                        else -> return null
                    }
                } finally {
                    conn.disconnect()
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    internal fun httpsUri(raw: String): URI? {
        val uri = runCatching { URI(raw.trim()) }.getOrNull() ?: return null
        return uri.takeIf {
            it.scheme.equals("https", ignoreCase = true) &&
                it.host != null && it.rawUserInfo == null && it.port in -1..65535
        }
    }

    private fun decodeAvatar(conn: HttpURLConnection, target: Int): Bitmap? {
        val bytes = conn.inputStream.use { readBounded(it, MAX_AVATAR_BYTES) } ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (maxDim / sample > target) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inSampleSize = sample
        })
    }

    private fun readBounded(stream: java.io.InputStream, maxBytes: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = stream.read(buf, 0, minOf(buf.size, maxBytes - total + 1))
            if (n < 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun encode(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", USER_AGENT)
        }

    private fun get(url: String, username: String, accept: String = "application/vnd.github+json"): String {
        val conn = try {
            open(url)
        } catch (_: IOException) {
            throw FetchError.Offline
        }
        try {
            conn.setRequestProperty("Accept", accept)
            val code = try {
                conn.responseCode
            } catch (_: IOException) {
                throw FetchError.Offline
            }
            when {
                code == 404 -> throw FetchError.NotFound(username)
                code == 403 || code == 429 -> throw FetchError.RateLimited
                code !in 200..299 -> throw FetchError.Server(code)
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } catch (e: FetchError) {
            throw e
        } catch (_: IOException) {
            throw FetchError.Offline
        } finally {
            conn.disconnect()
        }
    }
}
