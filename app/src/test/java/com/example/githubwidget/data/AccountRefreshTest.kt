package com.example.githubwidget.data

import android.content.Context
import android.content.ContextWrapper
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

    @Test fun failedSnapshotWritePreservesLastSuccessfulAccount() = runBlocking {
        val cached = original.copy(totalLastYear = 2)
        Repository.signIn(Lookup(UserData(original, profile, 0L), null))
        assertTrue(Repository.refresh({ cached }, { profile }, { null }))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val snapshot = context.filesDir.resolve("account_v1.cache")
        val priorBytes = snapshot.readBytes()
        val invalidAvatar = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).apply { recycle() }
        assertFalse(Repository.refresh({ original }, { profile }, { invalidAvatar }))
        assertEquals(cached, Repository.data.value?.contributions)
        assertTrue(snapshot.readBytes().contentEquals(priorBytes))
        assertTrue(Repository.refreshState.value is RefreshState.Failed)

        // Rebind to simulate reopening the on-disk account after the failed refresh.
        Repository.init(object : ContextWrapper(context) {
            override fun getApplicationContext(): Context = this
        })
        assertEquals(cached, Repository.data.value?.contributions)
        Repository.init(context)

        val staging = context.filesDir.resolve("account_v1.cache.tmp")
        assertTrue(staging.mkdir())
        try {
            assertFalse(Repository.signOut())
            assertTrue(snapshot.readBytes().contentEquals(priorBytes))
            assertEquals("octocat", Repository.username.value)
        } finally {
            staging.delete()
        }
        assertTrue(Repository.signOut())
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
