package com.example.githubwidget.data

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import com.example.githubwidget.design.NumberFont
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.widget.RefreshWorker
import com.example.githubwidget.widget.StreakRolloverWorker
import com.example.githubwidget.widget.WidgetUpdater
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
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
import java.io.FileNotFoundException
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
    private const val KEY_SAVED_ACCOUNTS = "saved_accounts"
    private const val KEY_DESIGN = "design_v3"
    private const val KEY_REFRESH_HOURS = "refresh_hours"
    private const val KEY_NUMBER_FONT = "number_font"
    private const val CACHE_FILE = "contributions_v3.json"
    private const val AVATAR_FILE = "avatar_v4.cache"

    val REFRESH_CHOICES = listOf(1, 3, 6, 12)
    private const val DEFAULT_REFRESH_HOURS = 3

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fetchLock = Mutex()
    private val accountLock = Any()
    private var accountGeneration = 0L
    private var cachedAccountGeneration = 0L
    private var widgetJob: Job? = null

    private val _username = MutableStateFlow("")
    val username: StateFlow<String> = _username.asStateFlow()

    private val _savedAccounts = MutableStateFlow<List<String>>(emptyList())
    val savedAccounts: StateFlow<List<String>> = _savedAccounts.asStateFlow()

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
        if (initialized && app === context.applicationContext) return
        app = context.applicationContext
        val prefs = prefs()
        _username.value = prefs.getString(KEY_USERNAME, "").orEmpty()
        _savedAccounts.value = loadSavedAccounts(prefs, _username.value)
        _design.value = WidgetDesign.fromJson(prefs.getString(KEY_DESIGN, null))
        _refreshHours.value = prefs.getInt(KEY_REFRESH_HOURS, DEFAULT_REFRESH_HOURS)
        _numberFont.value = NumberFont.fromName(prefs.getString(KEY_NUMBER_FONT, null))
        _data.value = readCache()?.takeIf { it.contributions.username.equals(_username.value, true) }
        if (_data.value != null) {
            _avatar.value = readAvatar(_username.value)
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
        val generation = synchronized(accountLock) {
            accountGeneration++
            val updatedAccounts = addSavedAccountLocked(login)
            prefs().edit()
                .putString(KEY_USERNAME, login)
                .putString(KEY_SAVED_ACCOUNTS, encodeSavedAccounts(updatedAccounts))
                .apply()
            _username.value = login
            _savedAccounts.value = updatedAccounts
            _data.value = lookup.data
            _avatar.value = lookup.avatar
            _refreshState.value = RefreshState.Idle
            accountGeneration
        }
        scope.launch {
            synchronized<Unit>(accountLock) {
                if (generation != accountGeneration) return@launch
                if (cachedAccountGeneration != generation) {
                    writeAvatar(login, lookup.avatar)
                    writeCache(lookup.data)
                    cachedAccountGeneration = generation
                }
            }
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
            contributionsFile().delete()
            File(app.filesDir, "$CACHE_FILE.tmp").delete()
            app.getSharedPreferences("gh_widget_cache", Context.MODE_PRIVATE).edit().remove("data_json").apply()
            writeAvatar("", null)
            ReviewInbox.clear(app)
            _username.value = ""
            _data.value = null
            _avatar.value = null
            _refreshState.value = RefreshState.Idle
            RefreshWorker.cancel(app)
            StreakRolloverWorker.cancel(app)
        }
        scope.launch { WidgetUpdater.updateAll(app) }
    }

    /** Switches to another saved GitHub account by fetching its latest data and signing in. */
    suspend fun switchAccount(username: String): Result<Lookup> {
        val cleaned = GitHubApi.cleanUsername(username)
        if (cleaned.equals(_username.value, ignoreCase = true) && _data.value != null) {
            return Result.success(Lookup(_data.value!!, _avatar.value))
        }
        val result = lookup(cleaned)
        result.onSuccess { signIn(it) }
        return result
    }

    /** Removes a saved account from the quick-switcher list (does not sign out the active account). */
    fun removeSavedAccount(username: String) {
        synchronized(accountLock) {
            val updated = _savedAccounts.value.filterNot { it.equals(username, ignoreCase = true) }
            prefs().edit().putString(KEY_SAVED_ACCOUNTS, encodeSavedAccounts(updated)).apply()
            _savedAccounts.value = updated
        }
    }

    private fun loadSavedAccounts(prefs: android.content.SharedPreferences, current: String): List<String> {
        val raw = prefs.getString(KEY_SAVED_ACCOUNTS, null).orEmpty()
        val parsed = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        if (current.isNotBlank() && parsed.none { it.equals(current, ignoreCase = true) }) {
            parsed.add(0, current)
        }
        return parsed.distinctBy { it.lowercase() }
    }

    private fun addSavedAccountLocked(login: String): List<String> {
        if (login.isBlank()) return _savedAccounts.value
        val existing = _savedAccounts.value.filterNot { it.equals(login, ignoreCase = true) }
        return listOf(login) + existing
    }

    private fun encodeSavedAccounts(accounts: List<String>): String = accounts.joinToString(",")

    internal fun scheduleForSignedInAccount(schedule: () -> Unit) {
        synchronized(accountLock) {
            if (hasUser) schedule()
        }
    }

    // ---------------------------------------------------------------- refresh

    /** True when the cached data is older than [maxAgeMinutes] (or missing). */
    fun isStale(maxAgeMinutes: Long = 30): Boolean {
        val at = _data.value?.fetchedAt ?: return true
        return !isCacheFresh(at, System.currentTimeMillis(), maxAgeMinutes * 60_000)
    }

    /** Fire-and-forget refresh used by the UI (pull to refresh, app open). */
    fun refreshAsync(includeReviewWidgets: Boolean = false) {
        scope.launch {
            if (includeReviewWidgets) refreshWidgets() else refresh()
        }
    }

    internal suspend fun refreshWidgets(): Boolean = coroutineScope {
        val inboxIds = WidgetUpdater.reviewInboxIds(app)
        if (inboxIds.isNotEmpty()) launch {
            ReviewInbox.refresh(app, username.value)
            WidgetUpdater.update(app, inboxIds)
        }
        refresh()
    }

    /**
     * Downloads fresh data and repaints the widgets. On failure the old data
     * stays on screen and [refreshState] carries a friendly message.
     */
    suspend fun refresh(): Boolean = refresh(
        GitHubApi::fetchContributions,
        GitHubApi::fetchProfile,
        { GitHubApi.fetchAvatar(it) },
    )

    private data class RefreshAccount(
        val name: String,
        val generation: Long,
        val profile: Profile?,
        val hasAvatar: Boolean,
    )

    internal suspend fun refresh(
        fetchContributions: (String) -> Contributions,
        fetchProfile: (String) -> Profile,
        fetchAvatar: (String) -> Bitmap?,
    ): Boolean = fetchLock.withLock {
        val account = synchronized(accountLock) {
            val name = _username.value
            if (name.isBlank()) return false
            _refreshState.value = RefreshState.Loading
            RefreshAccount(name, accountGeneration, _data.value?.profile, _avatar.value != null)
        }
        try {
            withContext(Dispatchers.IO) {
                val contributions = fetchContributions(account.name)
                val oldProfile = account.profile
                val profileFresh = oldProfile != null &&
                    isCacheFresh(oldProfile.fetchedAt, System.currentTimeMillis(), 24 * 3_600_000L)
                val profile = if (profileFresh) oldProfile else try {
                    fetchProfile(account.name)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    oldProfile
                }
                val avatar = profile?.takeIf { !profileFresh || !account.hasAvatar }
                    ?.let { fetchAvatar(it.avatarUrl) }
                val fresh = UserData(contributions, profile, System.currentTimeMillis())
                synchronized(accountLock) {
                    ensureActive()
                    if (account.generation != accountGeneration) return@withContext false
                    if (avatar != null) {
                        _avatar.value = avatar
                    }
                    if (avatar != null || cachedAccountGeneration != account.generation) {
                        writeAvatar(account.name, _avatar.value)
                    }
                    writeCache(fresh)
                    cachedAccountGeneration = account.generation
                    _data.value = fresh
                    _refreshState.value = RefreshState.Idle
                }
                WidgetUpdater.updateAll(app)
                true
            }
        } catch (e: CancellationException) {
            synchronized<Unit>(accountLock) {
                if (account.generation == accountGeneration) _refreshState.value = RefreshState.Idle
            }
            throw e
        } catch (e: Exception) {
            val missingData = synchronized(accountLock) {
                if (account.generation != accountGeneration) return false
                _refreshState.value = RefreshState.Failed(
                    (e as? FetchError)?.message ?: FetchError.Offline.message
                )
                _data.value == null
            }
            if (missingData) WidgetUpdater.updateAll(app)
            else WidgetUpdater.update(app, WidgetUpdater.streakIds(app))
            false
        }
    }

    fun clearError() = synchronized<Unit>(accountLock) {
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

    private fun contributionsFile() = AtomicFile(File(app.filesDir, CACHE_FILE))

    private fun writeCache(d: UserData) {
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
        runCatching {
            val file = contributionsFile()
            val output = file.startWrite()
            try {
                output.write(root.toString().toByteArray(Charsets.UTF_8))
                file.finishWrite(output)
            } catch (failure: Exception) {
                file.failWrite(output)
                throw failure
            }
        }
    }

    private fun readCache(): UserData? = runCatching {
        val json = try {
            contributionsFile().readFully().toString(Charsets.UTF_8)
        } catch (_: FileNotFoundException) {
            return readLegacyCache()
        }
        val root = JSONObject(json)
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

    internal fun accountSession(username: String): Long? = synchronized(accountLock) {
        accountGeneration.takeIf { _username.value == username }
    }

    internal fun publishForAccount(username: String, session: Long, publish: () -> Unit): Boolean =
        synchronized(accountLock) {
            if (_username.value != username || accountGeneration != session) return@synchronized false
            publish()
            true
        }

    private fun avatarFile() = android.util.AtomicFile(File(app.filesDir, AVATAR_FILE))

    private fun readAvatar(username: String): Bitmap? = runCatching {
        java.io.DataInputStream(avatarFile().openRead()).use {
            if (it.readUTF().equals(username, ignoreCase = true)) BitmapFactory.decodeStream(it) else null
        }
    }.getOrNull()

    private fun writeAvatar(username: String, bmp: Bitmap?) {
        val file = avatarFile()
        File(app.filesDir, "avatar.png").delete()
        if (bmp == null) {
            file.delete()
            return
        }
        runCatching {
            val output = file.startWrite()
            try {
                val record = java.io.DataOutputStream(output)
                record.writeUTF(username)
                check(bmp.compress(Bitmap.CompressFormat.PNG, 100, record))
                record.flush()
                file.finishWrite(output)
            } catch (failure: Exception) {
                file.failWrite(output)
                throw failure
            }
        }
    }
}
