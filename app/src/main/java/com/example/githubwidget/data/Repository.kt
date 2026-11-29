package com.example.githubwidget.data

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.githubwidget.design.NumberFont
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.widget.RefreshWorker
import com.example.githubwidget.widget.WidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

sealed interface RefreshState {
    object Idle : RefreshState
    object Loading : RefreshState
    data class Failed(val message: String) : RefreshState
}

/** A looked-up account that hasn't been saved yet (onboarding "Is this you?"). */
data class Lookup(val data: UserData, val avatar: Bitmap?)

/**
 * Single source of truth for the app and the widget: the username, the cached
 * graph, the avatar, the widget design and the app settings.
 *
 * Everything is persisted locally, so the widget always has something to show
 * even when the phone is offline.
 */
@SuppressLint("StaticFieldLeak") // Holds only the Application context, never an Activity.
object Repository {

    /** Old installs stored the username here — keep reading it so updates stay signed in. */
    private const val PREFS = "github_widget_prefs"
    private const val KEY_USERNAME = "username"
    private const val KEY_DESIGN = "design_v3"
    private const val KEY_REFRESH_HOURS = "refresh_hours"
    private const val KEY_NUMBER_FONT = "number_font"
    private const val CACHE_FILE = "contributions_v3.json"
    private const val AVATAR_FILE = "avatar.png"

    val REFRESH_CHOICES = listOf(1, 3, 6, 12)
    private const val DEFAULT_REFRESH_HOURS = 3

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fetchLock = Mutex()
    private val storageLock = Mutex()
    private val accountLock = Any()
    private var accountGeneration = 0L
    private var persistedUsername: String? = null
    private var widgetJob: Job? = null

    private val _username = MutableStateFlow("")
    val username: StateFlow<String> = _username.asStateFlow()

    private val _data = MutableStateFlow<UserData?>(null)
    val data: StateFlow<UserData?> = _data.asStateFlow()

    private val _avatar = MutableStateFlow<Bitmap?>(null)
    val avatar: StateFlow<Bitmap?> = _avatar.asStateFlow()

    private val _design = MutableStateFlow(WidgetDesign())
    val design: StateFlow<WidgetDesign> = _design.asStateFlow()

    private val _refreshHours = MutableStateFlow(DEFAULT_REFRESH_HOURS)
    val refreshHours: StateFlow<Int> = _refreshHours.asStateFlow()

    private val _numberFont = MutableStateFlow(NumberFont.SYSTEM)
    val numberFont: StateFlow<NumberFont> = _numberFont.asStateFlow()

    private val _refreshState = MutableStateFlow<RefreshState>(RefreshState.Idle)
    val refreshState: StateFlow<RefreshState> = _refreshState.asStateFlow()

    @Volatile
    private var initialized = false

    /** Safe to call many times (Application, widget provider, worker). Loads synchronously from disk. */
    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        app = context.applicationContext
        val prefs = prefs()
        _username.value = prefs.getString(KEY_USERNAME, "").orEmpty()
        _design.value = WidgetDesign.fromJson(prefs.getString(KEY_DESIGN, null))
        _refreshHours.value = prefs.getInt(KEY_REFRESH_HOURS, DEFAULT_REFRESH_HOURS)
        _numberFont.value = NumberFont.fromName(prefs.getString(KEY_NUMBER_FONT, null))
        val cached = readCache()
        persistedUsername = cached?.contributions?.username
        _data.value = cached?.takeIf { it.contributions.username.equals(_username.value, true) }
        _avatar.value = _data.value?.let {
            runCatching { BitmapFactory.decodeFile(File(app.filesDir, AVATAR_FILE).path) }.getOrNull()
        }
        initialized = true
    }

    val hasUser: Boolean get() = _username.value.isNotBlank()

    // ---------------------------------------------------------------- account

    /** Fetches an account without saving it, so the user can confirm it's them. */
    internal suspend fun lookup(
        rawName: String,
        fetchContributions: (String) -> Contributions = GitHubApi::fetchContributions,
        fetchProfile: (String) -> Profile = GitHubApi::fetchProfile,
        fetchAvatar: (String) -> Bitmap? = { GitHubApi.fetchAvatar(it) },
    ): Result<Lookup> = withContext(Dispatchers.IO) {
        val name = GitHubApi.cleanUsername(rawName)
        if (!GitHubApi.isValidUsername(name)) {
            return@withContext Result.failure(
                IllegalArgumentException("That doesn't look like a GitHub username. It's the name after github.com/ in your profile link.")
            )
        }
        try {
            val lookup = coroutineScope {
                val contributions = async { fetchContributions(name) }
                val profile = try {
                    fetchProfile(name)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null // Profile metadata is optional, including when GitHub rate-limits it.
                }
                val c = contributions.await()
                val avatar = profile?.let { fetchAvatar(it.avatarUrl) }
                Lookup(UserData(c.copy(username = profile?.login ?: c.username), profile, System.currentTimeMillis()), avatar)
            }
            Result.success(lookup)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e as? FetchError ?: FetchError.Offline)
        }
    }

    /** Saves a confirmed account and updates every widget right away. */
    fun signIn(lookup: Lookup) {
        val login = lookup.data.contributions.username
        synchronized(accountLock) {
            accountGeneration++
            prefs().edit().putString(KEY_USERNAME, login).apply()
            _username.value = login
            _data.value = lookup.data
            _avatar.value = lookup.avatar
            _refreshState.value = RefreshState.Idle
        }
        scope.launch {
            persistAccount()
            WidgetUpdater.updateAll(app)
        }
        RefreshWorker.schedule(app, _refreshHours.value)
        if (WidgetUpdater.reviewInboxIds(app).isNotEmpty()) RefreshWorker.runOnce(app)
    }

    /** Forgets the account and its cached data. The design is kept. */
    fun signOut() {
        synchronized(accountLock) {
            accountGeneration++
            prefs().edit().remove(KEY_USERNAME).apply()
            _username.value = ""
            _data.value = null
            _avatar.value = null
            _refreshState.value = RefreshState.Idle
        }
        scope.launch {
            persistAccount()
            WidgetUpdater.updateAll(app)
        }
    }

    // ---------------------------------------------------------------- refresh

    /** True when the cached data is older than [maxAgeMinutes] (or missing). */
    fun isStale(maxAgeMinutes: Long = 30): Boolean {
        val at = _data.value?.fetchedAt ?: return true
        return System.currentTimeMillis() - at > maxAgeMinutes * 60_000
    }

    /** Fire-and-forget refresh used by the UI (pull to refresh, app open). */
    fun refreshAsync() {
        scope.launch { refresh() }
    }

    /**
     * Downloads fresh data and repaints the widgets. On failure the old data
     * stays on screen and [refreshState] carries a friendly message.
     */
    suspend fun refresh(): Boolean = refresh(
        GitHubApi::fetchContributions, GitHubApi::fetchProfile, { GitHubApi.fetchAvatar(it) },
    )

    internal suspend fun refresh(
        fetchContributions: (String) -> Contributions,
        fetchProfile: (String) -> Profile,
        fetchAvatar: (String) -> Bitmap?,
    ): Boolean = fetchLock.withLock {
        val (name, generation, old) = synchronized(accountLock) {
            val name = _username.value
            if (name.isBlank()) return false
            _refreshState.value = RefreshState.Loading
            Triple(name, accountGeneration, _data.value)
        }
        try {
            val (contributions, profile, avatar) = withContext(Dispatchers.IO) {
                val oldProfile = old?.profile
                val profileFresh = oldProfile != null &&
                    System.currentTimeMillis() - oldProfile.fetchedAt < 24 * 3_600_000L
                val contributions = fetchContributions(name)
                val profile = if (profileFresh) oldProfile else try {
                    fetchProfile(name)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    oldProfile
                }
                val avatar = if (!profileFresh && profile != null) fetchAvatar(profile.avatarUrl) else null
                Triple(contributions, profile, avatar)
            }
            synchronized(accountLock) {
                if (accountGeneration != generation) return false
                _data.value = UserData(contributions, profile, System.currentTimeMillis())
                if (avatar != null) _avatar.value = avatar
                _refreshState.value = RefreshState.Idle
            }
            persistAccount()
            WidgetUpdater.updateAll(app)
            true
        } catch (e: CancellationException) {
            synchronized(accountLock) {
                if (accountGeneration == generation) _refreshState.value = RefreshState.Idle
            }
            throw e
        } catch (e: Exception) {
            val hasCachedData = synchronized(accountLock) {
                if (accountGeneration != generation) return false
                _refreshState.value = RefreshState.Failed(
                    (e as? FetchError)?.message ?: FetchError.Offline.message
                )
                _data.value != null
            }
            if (hasCachedData) WidgetUpdater.update(app, WidgetUpdater.streakIds(app))
            else WidgetUpdater.updateAll(app)
            false
        }
    }

    fun clearError() {
        if (_refreshState.value is RefreshState.Failed) _refreshState.value = RefreshState.Idle
    }

    // ---------------------------------------------------------------- design & settings

    fun updateDesign(transform: (WidgetDesign) -> WidgetDesign) {
        val changed = transform(_design.value)
        val next = if (changed.layout in listOf(com.example.githubwidget.design.WidgetLayout.CLASSIC, com.example.githubwidget.design.WidgetLayout.GRAPH, com.example.githubwidget.design.WidgetLayout.NUMBERS)) {
            changed.copy(contributionLayout = changed.layout)
        } else changed
        if (next == _design.value) return
        _design.value = next
        prefs().edit().putString(KEY_DESIGN, next.toJson()).apply()
        // Coalesce rapid changes (sliders) into one widget repaint.
        widgetJob?.cancel()
        widgetJob = scope.launch {
            delay(250)
            WidgetUpdater.updateAll(app)
        }
    }

    fun resetDesign() = updateDesign { WidgetDesign() }

    fun setNumberFont(font: NumberFont) {
        _numberFont.value = font
        prefs().edit().putString(KEY_NUMBER_FONT, font.name).apply()
        // The widgets draw their text in this font, so repaint them.
        scope.launch { WidgetUpdater.updateAll(app) }
    }

    fun setRefreshHours(hours: Int) {
        _refreshHours.value = hours
        prefs().edit().putInt(KEY_REFRESH_HOURS, hours).apply()
        if (hasUser) RefreshWorker.schedule(app, hours, replace = true)
    }

    // ---------------------------------------------------------------- storage

    private fun prefs() = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private suspend fun persistAccount(): Unit = withContext(Dispatchers.IO) {
        storageLock.withLock {
            // Sample after acquiring the storage lock so delayed jobs always save the latest account.
            val (data, avatar) = synchronized(accountLock) { _data.value to _avatar.value }
            if (data == null) {
                writeAvatar(null)
                File(app.filesDir, CACHE_FILE).delete()
                persistedUsername = null
                app.getSharedPreferences("gh_widget_cache", Context.MODE_PRIVATE).edit().remove("data_json").apply()
            } else {
                // Clear the old image before making another account's cache visible to startup.
                val login = data.contributions.username
                if (!login.equals(persistedUsername, ignoreCase = true)) writeAvatar(null)
                if (writeCache(data)) {
                    persistedUsername = login
                    writeAvatar(avatar)
                }
            }
        }
    }

    private fun writeCache(d: UserData): Boolean {
        val days = JSONArray()
        d.contributions.days.forEach {
            days.put(JSONArray().put(it.date.toString()).put(it.count).put(it.level))
        }
        val root = JSONObject()
            .put("username", d.contributions.username)
            .put("total", d.contributions.totalLastYear)
            .put("days", days)
            .put("fetchedAt", d.fetchedAt)
        d.profile?.let {
            root.put("profile", JSONObject().put("login", it.login).put("name", it.name ?: "").put("avatar", it.avatarUrl)
                .put("publicRepos", it.publicRepos).put("profileFetchedAt", it.fetchedAt).put("followers", it.followers).put("following", it.following).put("website", it.website)
                .put("socialLinks", org.json.JSONArray().apply {
                    it.socialLinks.forEach { link -> put(JSONObject().put("label", link.label).put("url", link.url)) }
                }))
        }
        return runCatching {
            val tmp = File(app.filesDir, "$CACHE_FILE.tmp")
            tmp.writeText(root.toString())
            tmp.renameTo(File(app.filesDir, CACHE_FILE))
        }.getOrDefault(false)
    }

    private fun readCache(): UserData? = runCatching {
        val file = File(app.filesDir, CACHE_FILE)
        if (!file.exists()) return readLegacyCache()
        val root = JSONObject(file.readText())
        val arr = root.getJSONArray("days")
        val days = List(arr.length()) { i ->
            val e = arr.getJSONArray(i)
            Day(LocalDate.parse(e.getString(0)), e.getInt(1), e.getInt(2))
        }
        val p = root.optJSONObject("profile")
        UserData(
            Contributions(root.getString("username"), root.optInt("total"), days),
            p?.let {
                val links = it.optJSONArray("socialLinks")
                Profile(it.getString("login"), it.optString("name").ifBlank { null }, it.getString("avatar"),
                    publicRepos = if (it.has("publicRepos") && !it.isNull("publicRepos")) it.optInt("publicRepos") else null,
                    followers = if (it.has("followers") && !it.isNull("followers")) it.optInt("followers") else null,
                    following = if (it.has("following") && !it.isNull("following")) it.optInt("following") else null,
                    website = GitHubApi.webUrl(it.optString("website")),
                    fetchedAt = it.optLong("profileFetchedAt"),
                    socialLinks = (0 until (links?.length() ?: 0)).mapNotNull { i ->
                        val link = links!!.getJSONObject(i)
                        GitHubApi.webUrl(link.optString("url"))?.let { url -> ProfileLink(link.optString("label"), url) }
                    },
                )
            },
            root.optLong("fetchedAt"),
        )
    }.getOrNull()

    /** Reads the v2 cache so upgraders see their graph instantly. */
    private fun readLegacyCache(): UserData? = runCatching {
        val p = app.getSharedPreferences("gh_widget_cache", Context.MODE_PRIVATE)
        val root = JSONObject(p.getString("data_json", null) ?: return null)
        val arr = root.getJSONArray("days")
        val days = List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Day(LocalDate.parse(o.getString("date")), o.optInt("count"), o.optInt("level"))
        }
        UserData(
            Contributions(root.getString("username"), root.optInt("total"), days),
            null,
            // Force a refresh soon so the profile and avatar get filled in.
            0L,
        )
    }.getOrNull()

    private fun writeAvatar(bmp: Bitmap?) {
        val f = File(app.filesDir, AVATAR_FILE)
        if (bmp == null) {
            f.delete()
            return
        }
        runCatching { f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
}
