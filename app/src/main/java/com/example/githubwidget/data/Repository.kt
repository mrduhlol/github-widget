package com.example.githubwidget.data

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import android.util.Log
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
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.FileNotFoundException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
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
    private const val SNAPSHOT_FILE = "account_v1.cache"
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

    private val _language = MutableStateFlow("")
    val language: StateFlow<String> = _language.asStateFlow()

    private val _refreshState = MutableStateFlow<RefreshState>(RefreshState.Idle)
    val refreshState: StateFlow<RefreshState> = _refreshState.asStateFlow()

    @Volatile
    private var initialized = false

    /** Safe to call many times (Application, widget provider, worker). Loads synchronously from disk. */
    @Synchronized
    fun init(context: Context) {
        if (initialized && app === context.applicationContext) return
        synchronized(accountLock) {
            app = context.applicationContext
            accountGeneration++
            cachedAccountGeneration = 0L
            val prefs = prefs()
            val file = File(app.filesDir, SNAPSHOT_FILE)
            val snapshot = if (file.exists()) readSnapshot(file) else readPreviousAccount()
            val login = snapshot?.data?.contributions?.username
                ?: if (file.exists()) "" else prefs.getString(KEY_USERNAME, "").orEmpty()
            _username.value = login
            _savedAccounts.value = loadSavedAccounts(prefs, login)
            _design.value = WidgetDesign.fromJson(prefs.getString(KEY_DESIGN, null))
            _refreshHours.value = prefs.getInt(KEY_REFRESH_HOURS, DEFAULT_REFRESH_HOURS)
            _numberFont.value = NumberFont.fromName(prefs.getString(KEY_NUMBER_FONT, null))
            _language.value = AppLocale.getLanguageTag(app)
            _data.value = snapshot?.data
            _avatar.value = snapshot?.avatar
            _refreshState.value = RefreshState.Idle
            initialized = true
        }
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
                val contributions = async {
                    try {
                        Result.success(fetchContributions(name))
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Result.failure(e)
                    }
                }
                val profile = try {
                    fetchProfile(name)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null // Profile metadata is optional, including when GitHub rate-limits it.
                }
                val calendar = contributions.await()
                val c = calendar.getOrElse { failure ->
                    if (profile == null) throw failure
                    Contributions(profile.login, 0, emptyList())
                }
                val avatar = profile?.let { fetchAvatar(it.avatarUrl) }
                val fetchedAt = if (calendar.isSuccess) System.currentTimeMillis() else 0L
                Lookup(UserData(c.copy(username = profile?.login ?: c.username), profile, fetchedAt), avatar)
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
            synchronized(accountLock) {
                if (generation != accountGeneration) return@launch
                val retry = if (cachedAccountGeneration == generation) {
                    false
                } else if (persistSnapshot(lookup)) {
                    cachedAccountGeneration = generation
                    lookup.data.fetchedAt == 0L
                } else {
                    _refreshState.value = RefreshState.Failed("Couldn't save GitHub activity. Trying again soon.")
                    true
                }
                if (retry || WidgetUpdater.reviewInboxIds(app).isNotEmpty()) {
                    RefreshWorker.runOnce(app, followUp = true)
                }
            }
            WidgetUpdater.updateAll(app)
        }
        RefreshWorker.schedule(app, _refreshHours.value)
    }

    /** Forgets the account and its cached data. The design is kept. */
    fun signOut(): Boolean {
        synchronized(accountLock) {
            if (!persistSnapshot(null)) return false
            accountGeneration++
            widgetJob?.cancel()
            ReviewInbox.clear(app)
            _username.value = ""
            _data.value = null
            _avatar.value = null
            _refreshState.value = RefreshState.Idle
            RefreshWorker.cancel(app)
            StreakRolloverWorker.cancel(app)
        }
        scope.launch { WidgetUpdater.updateAll(app) }
        return true
    }

    /** Switches to another saved GitHub account by fetching its latest data and signing in. */
    suspend fun switchAccount(username: String): Result<Lookup> {
        val cleaned = GitHubApi.cleanUsername(username)
        synchronized(accountLock) {
            val current = _data.value
            if (current != null && cleaned.equals(_username.value, ignoreCase = true)) {
                return Result.success(Lookup(current, _avatar.value))
            }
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

    internal data class AccountSnapshot(
        val username: String,
        val data: UserData?,
        val avatar: Bitmap?,
        val refreshState: RefreshState,
    )

    internal fun snapshot(): AccountSnapshot = synchronized(accountLock) {
        AccountSnapshot(_username.value, _data.value, _avatar.value, _refreshState.value)
    }

    internal fun scheduleForSignedInAccount(schedule: () -> Unit) {
        synchronized(accountLock) {
            if (hasUser) schedule()
        }
    }

    // ---------------------------------------------------------------- refresh

    /** True when the cached data is older than [maxAgeMinutes] (or missing). */
    fun isStale(maxAgeMinutes: Long = 30): Boolean {
        val snapshot = snapshot()
        val data = snapshot.data ?: return true
        return data.fetchedAt == 0L ||
            (snapshot.avatar == null && !data.profile?.avatarUrl.isNullOrEmpty()) ||
            System.currentTimeMillis() - data.fetchedAt > maxAgeMinutes * 60_000
    }

    /** Fire-and-forget refresh used by the UI (pull to refresh, app open). */
    fun refreshAsync(includeReviewWidgets: Boolean = false) {
        scope.launch {
            if (includeReviewWidgets) refreshWidgets() else refresh()
        }
    }

    internal enum class RefreshOutcome { UPDATED, SKIPPED, TRANSIENT_FAILURE, PERMANENT_FAILURE }

    internal suspend fun refreshWidgets(): RefreshOutcome = coroutineScope {
        val inboxIds = WidgetUpdater.reviewInboxIds(app)
        val review = if (inboxIds.isEmpty()) null else async {
            val refreshed = ReviewInbox.refresh(app, username.value)
            WidgetUpdater.update(app, inboxIds)
            refreshed
        }
        val outcome = refreshFromNetwork(excludeReviewWidgets = true)
        if (review?.await() == false) RefreshOutcome.TRANSIENT_FAILURE else outcome
    }

    private suspend fun refreshFromNetwork(excludeReviewWidgets: Boolean = false): RefreshOutcome =
        refreshAccount(
            GitHubApi::fetchContributions, GitHubApi::fetchProfile, { GitHubApi.fetchAvatar(it) },
            excludeReviewWidgets,
        )

    /** Downloads fresh data and repaints widgets, retaining the last snapshot on failure. */
    suspend fun refresh(): Boolean = refreshFromNetwork() == RefreshOutcome.UPDATED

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
    ): Boolean = refreshAccount(fetchContributions, fetchProfile, fetchAvatar) == RefreshOutcome.UPDATED

    private suspend fun refreshAccount(
        fetchContributions: (String) -> Contributions,
        fetchProfile: (String) -> Profile,
        fetchAvatar: (String) -> Bitmap?,
        excludeReviewWidgets: Boolean = false,
    ): RefreshOutcome = fetchLock.withLock {
        val account = synchronized(accountLock) {
            val name = _username.value
            if (name.isBlank()) return RefreshOutcome.SKIPPED
            _refreshState.value = RefreshState.Loading
            RefreshAccount(name, accountGeneration, _data.value?.profile, _avatar.value != null)
        }
        try {
            withContext(Dispatchers.IO) {
                val contributions = fetchContributions(account.name)
                val oldProfile = account.profile
                val profileFresh = oldProfile != null &&
                    System.currentTimeMillis() - oldProfile.fetchedAt < 24 * 3_600_000L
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
                    if (account.generation != accountGeneration) return@withContext RefreshOutcome.SKIPPED
                    val snapshot = Lookup(fresh, avatar ?: _avatar.value)
                    if (!persistSnapshot(snapshot)) throw IOException("Couldn't save GitHub activity.")
                    cachedAccountGeneration = account.generation
                    _data.value = fresh
                    _avatar.value = snapshot.avatar
                    _refreshState.value = RefreshState.Idle
                }
                repaintAfterRefresh(excludeReviewWidgets)
                RefreshOutcome.UPDATED
            }
        } catch (e: CancellationException) {
            synchronized<Unit>(accountLock) {
                if (account.generation == accountGeneration) _refreshState.value = RefreshState.Idle
            }
            throw e
        } catch (e: Exception) {
            val missingData = synchronized(accountLock) {
                if (account.generation != accountGeneration) return RefreshOutcome.SKIPPED
                _refreshState.value = RefreshState.Failed(
                    when (e) {
                        is FetchError -> e.message
                        is IOException -> "Couldn't save GitHub activity. Trying again soon."
                        else -> FetchError.Offline.message
                    }
                )
                _data.value == null
            }
            if (missingData) repaintAfterRefresh(excludeReviewWidgets)
            else WidgetUpdater.update(app, WidgetUpdater.streakIds(app))
            if (e is FetchError.NotFound) RefreshOutcome.PERMANENT_FAILURE else RefreshOutcome.TRANSIENT_FAILURE
        }
    }

    private fun repaintAfterRefresh(excludeReviewWidgets: Boolean) {
        val ids = WidgetUpdater.widgetIds(app)
        val reviewIds = if (excludeReviewWidgets) WidgetUpdater.reviewInboxIds(app).toSet() else emptySet()
        WidgetUpdater.update(app, ids.filterNot { it in reviewIds }.toIntArray())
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

    fun setLanguage(tag: String) {
        val normalized = AppLanguage.fromTag(tag).tag
        AppLocale.setLanguageTag(app, normalized)
        _language.value = normalized
        scope.launch { WidgetUpdater.updateAll(app) }
    }

    fun syncLanguage(context: Context = app, localeListOverride: android.os.LocaleList? = null): String {
        val resolved = AppLocale.syncFromSystem(context, localeListOverride)
        _language.value = resolved
        return resolved
    }

    // ---------------------------------------------------------------- storage

    private fun prefs() = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun contributionsFile() = AtomicFile(File(app.filesDir, CACHE_FILE))

    private fun encodeData(d: UserData): ByteArray {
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
        return root.toString().toByteArray(Charsets.UTF_8)
    }

    // A single replacement publishes the complete account, including its avatar, or a signed-out marker.
    // Both paths preserve the previous file if encoding, syncing, or the atomic rename fails.
    private fun persistSnapshot(snapshot: Lookup?): Boolean {
        val file = File(app.filesDir, SNAPSHOT_FILE)
        val staging = File(app.filesDir, "$SNAPSHOT_FILE.tmp")
        try {
            FileOutputStream(staging).use { stream ->
                val output = DataOutputStream(stream)
                if (snapshot == null) {
                    output.writeInt(0)
                } else {
                    val graph = encodeData(snapshot.data)
                    output.writeInt(graph.size)
                    output.write(graph)
                    val avatar = snapshot.avatar
                    output.writeBoolean(avatar != null)
                    if (avatar != null) {
                        if (avatar.isRecycled || !avatar.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                            throw IOException("Avatar encoding failed")
                        }
                    }
                }
                output.flush()
                stream.fd.sync()
            }
            Files.move(staging.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (e: Exception) {
            Log.w("GHWidget", "Could not save account snapshot", e)
            if (staging.isFile) staging.delete()
            return false
        }

        // Readers prefer the new file even if interruption delays this legacy cleanup.
        if (prefs().contains(KEY_USERNAME)) prefs().edit().remove(KEY_USERNAME).apply()
        contributionsFile().delete()
        File(app.filesDir, "$CACHE_FILE.tmp").delete()
        avatarFile().delete()
        File(app.filesDir, "avatar.png").delete()
        val legacyPrefs = app.getSharedPreferences("gh_widget_cache", Context.MODE_PRIVATE)
        if (legacyPrefs.contains("data_json")) legacyPrefs.edit().remove("data_json").apply()
        return true
    }

    private fun readSnapshot(file: File): Lookup? = runCatching {
        DataInputStream(file.inputStream().buffered()).use { input ->
            val size = input.readInt()
            if (size == 0) return null
            check(size > 0 && size < file.length())
            val bytes = ByteArray(size)
            input.readFully(bytes)
            val data = decodeData(bytes.toString(Charsets.UTF_8))
            Lookup(data, if (input.readBoolean()) BitmapFactory.decodeStream(input) else null)
        }
    }.getOrNull()

    private fun readPreviousAccount(): Lookup? {
        val login = prefs().getString(KEY_USERNAME, "").orEmpty()
        if (login.isBlank()) return null
        val data = readCache()?.takeIf { it.contributions.username.equals(login, ignoreCase = true) } ?: return null
        return Lookup(data, readAvatar(login))
    }

    private fun readCache(): UserData? = runCatching {
        val json = try {
            contributionsFile().readFully().toString(Charsets.UTF_8)
        } catch (_: FileNotFoundException) {
            return readLegacyCache()
        }
        decodeData(json)
    }.getOrNull()

    private fun decodeData(json: String): UserData {
        val root = JSONObject(json)
        val arr = root.getJSONArray("days")
        val days = List(arr.length()) { i ->
            val e = arr.getJSONArray(i)
            Day(LocalDate.parse(e.getString(0)), e.getInt(1), e.getInt(2))
        }
        val p = root.optJSONObject("profile")
        return UserData(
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
    }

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

    private fun avatarFile() = AtomicFile(File(app.filesDir, AVATAR_FILE))

    private fun readAvatar(username: String): Bitmap? = runCatching {
        DataInputStream(avatarFile().openRead()).use {
            if (it.readUTF().equals(username, ignoreCase = true)) BitmapFactory.decodeStream(it) else null
        }
    }.getOrNull()
}
