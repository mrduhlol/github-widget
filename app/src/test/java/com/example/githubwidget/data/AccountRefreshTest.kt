package com.example.githubwidget.data

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccountRefreshTest {
    private val profile = Profile("octocat", null, "https://example.com/avatar.png")
    private val original = Contributions("octocat", 1, emptyList())

    @Before fun initRepository() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        try {
            WorkManager.getInstance(context)
        } catch (_: IllegalStateException) {
            WorkManager.initialize(context, Configuration.Builder().build())
        }
        Repository.init(context)
    }

    @Test fun futureContributionAndProfileCacheRevalidateAfterClockRollback() = runBlocking {
        val futureTime = System.currentTimeMillis() + 86_400_000L
        val futureProfile = profile.copy(fetchedAt = futureTime)
        Repository.signIn(Lookup(UserData(original, futureProfile, futureTime), null))
        try {
            assertTrue(Repository.isStale())
            assertTrue(Repository.isStale(maxAgeMinutes = 10))
            val freshProfile = profile.copy(name = "Updated", fetchedAt = System.currentTimeMillis())
            var profileFetches = 0
            assertTrue(Repository.refresh({ original }, { profileFetches++; freshProfile }, { null }))
            assertEquals(1, profileFetches)
            assertEquals(freshProfile, Repository.data.value?.profile)
            assertFalse(Repository.isStale())
        } finally {
            Repository.signOut()
        }
    }

    @Test fun sameUsernameSignInDiscardsAnInFlightAvatarAndGraph() = runBlocking {
        Repository.signIn(Lookup(UserData(original, profile, 0L), null))
        val staleAvatar = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val downloading = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val pending = async {
            Repository.refresh({ original.copy(totalLastYear = 2) }, { profile }) {
                downloading.complete(Unit)
                check(release.await(5, TimeUnit.SECONDS))
                staleAvatar
            }
        }

        withTimeout(5_000) { downloading.await() }
        val replacement = UserData(original.copy(totalLastYear = 3), profile, 1L)
        val replacementAvatar = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        try {
            Repository.signOut()
            Repository.signIn(Lookup(replacement, replacementAvatar))
        } finally {
            release.countDown()
        }

        assertFalse(pending.await())
        assertSame(replacement, Repository.data.value)
        assertSame(replacementAvatar, Repository.avatar.value)
        assertEquals(RefreshState.Idle, Repository.refreshState.value)

        assertTrue(Repository.refresh({ original }, { throw FetchError.RateLimited }, { null }))
        assertEquals(original, Repository.data.value?.contributions)
        assertEquals(profile, Repository.data.value?.profile)
        assertSame(replacementAvatar, Repository.avatar.value)
    }

    @Test fun failedRefreshAfterSignOutLeavesStateIdle() = runBlocking {
        Repository.signIn(Lookup(UserData(original, null, 0L), null))
        val context = ApplicationProvider.getApplicationContext<Context>()
        val reviewPreferences = context.getSharedPreferences("review_inbox", Context.MODE_PRIVATE)
        val reviews = ReviewResults(1, emptyList(), System.currentTimeMillis())
        ReviewInbox.refresh(context, "octocat") { reviews }
        assertEquals(reviews, ReviewInbox.state.value?.results)
        assertTrue(reviewPreferences.contains("results"))
        val downloading = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val pending = async {
            Repository.refresh({
                downloading.complete(Unit)
                check(release.await(5, TimeUnit.SECONDS))
                throw FetchError.Offline
            }, { profile }, { null })
        }

        withTimeout(5_000) { downloading.await() }
        try {
            Repository.signOut()
            assertEquals(RefreshState.Idle, Repository.refreshState.value)
            assertNull(ReviewInbox.state.value)
            assertTrue(reviewPreferences.all.isEmpty())
        } finally {
            release.countDown()
        }

        assertFalse(pending.await())
        assertNull(Repository.data.value)
        assertNull(Repository.avatar.value)
        assertEquals(RefreshState.Idle, Repository.refreshState.value)
    }
}
