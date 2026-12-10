package com.example.githubwidget.data

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ReviewInboxTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val preferences get() = context.getSharedPreferences("review_inbox", Context.MODE_PRIVATE)

    @Suppress("UNCHECKED_CAST")
    private fun <T> flow(owner: Any, name: String): MutableStateFlow<T> =
        owner.javaClass.getDeclaredField(name).let {
            it.isAccessible = true
            it.get(owner) as MutableStateFlow<T>
        }

    @Before fun setUp() {
        flow<ReviewInboxState?>(ReviewInbox, "current").value = null
        flow<String>(Repository, "_username").value = "octocat"
        preferences.edit().clear().commit()
    }

    @After fun tearDown() {
        flow<ReviewInboxState?>(ReviewInbox, "current").value = null
        flow<String>(Repository, "_username").value = ""
        preferences.edit().clear().commit()
    }

    private fun seed(username: String = "octocat", fetchedAt: Long) {
        preferences.edit().putString("username", username).putString("results",
            JSONObject().put("items", org.json.JSONArray()).put("total_count", 7)
                .put("fetchedAt", fetchedAt).toString()).commit()
    }

    @Test fun futureCacheDoesNotSuppressRefreshAfterClockMovesBackwards() = runBlocking {
        seed(fetchedAt = System.currentTimeMillis() + 86_400_000)
        val fresh = ReviewResults(0, emptyList(), System.currentTimeMillis())
        var calls = 0
        ReviewInbox.refresh(context, "octocat") { calls++; fresh }
        assertEquals(1, calls)
        assertEquals(fresh, ReviewInbox.cached(context, "octocat").results)
        assertEquals(0, JSONObject(preferences.getString("results", null)!!).getInt("total_count"))
    }

    @Test fun recentCacheStillSuppressesDuplicateRefreshes() = runBlocking {
        seed(fetchedAt = System.currentTimeMillis())
        ReviewInbox.refresh(context, "octocat") { error("Recent cache should be reused") }
        assertEquals(7, ReviewInbox.state.value!!.results!!.total)
        assertFalse(ReviewInbox.state.value!!.failed)
    }

    @Test fun clearRemovesInMemoryAndPersistedResults() = runBlocking {
        seed(fetchedAt = System.currentTimeMillis())
        ReviewInbox.refresh(context, "octocat") { error("Recent cache should be reused") }
        assertEquals(7, ReviewInbox.state.value?.results?.total)
        assertTrue(preferences.contains("results"))

        ReviewInbox.clear(context)

        assertNull(ReviewInbox.state.value)
        assertTrue(preferences.all.isEmpty())
        assertEquals(ReviewInboxState("octocat"), ReviewInbox.cached(context, "octocat"))
    }

    @Test fun failedRefreshKeepsCacheAndRetriesImmediately() = runBlocking {
        seed(fetchedAt = System.currentTimeMillis() - 120_000)
        ReviewInbox.refresh(context, "octocat") { throw java.io.IOException("Offline") }
        assertTrue(ReviewInbox.state.value!!.failed)
        assertEquals(7, ReviewInbox.state.value!!.results!!.total)
        val fresh = ReviewResults(0, emptyList(), System.currentTimeMillis())
        ReviewInbox.refresh(context, "octocat") { fresh }
        assertEquals(ReviewInboxState("octocat", fresh), ReviewInbox.state.value)
    }

    @Test fun switchedAccountDiscardsInFlightResultsAndCannotReadOtherAccountsCache() = runBlocking {
        seed(fetchedAt = 0)
        ReviewInbox.refresh(context, "octocat") {
            flow<String>(Repository, "_username").value = "hubot"
            ReviewResults(99, emptyList(), System.currentTimeMillis())
        }
        assertNull(ReviewInbox.cached(context, "hubot").results)
        assertEquals(7, ReviewInbox.cached(context, "octocat").results!!.total)
        assertEquals(7, JSONObject(preferences.getString("results", null)!!).getInt("total_count"))
    }

    @Test fun signingBackIntoSameUsernameDiscardsOldReviewResults() = runBlocking {
        try {
            androidx.work.WorkManager.getInstance(context)
        } catch (_: IllegalStateException) {
            androidx.work.WorkManager.initialize(context, androidx.work.Configuration.Builder().build())
        }
        Repository.init(context)
        val lookup = Lookup(UserData(Contributions("octocat", 0, emptyList()), null, 0L), null)
        Repository.signIn(lookup)
        seed(fetchedAt = 0)

        ReviewInbox.refresh(context, "octocat") {
            Repository.signOut()
            Repository.signIn(lookup)
            ReviewResults(99, emptyList(), System.currentTimeMillis())
        }

        assertNull(ReviewInbox.state.value)
        assertNull(ReviewInbox.cached(context, "octocat").results)
        assertTrue(preferences.all.isEmpty())
    }
}
