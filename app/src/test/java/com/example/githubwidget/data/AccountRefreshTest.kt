package com.example.githubwidget.data

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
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
    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        try {
            WorkManager.getInstance(context)
        } catch (_: IllegalStateException) {
            WorkManager.initialize(context, Configuration.Builder().build())
        }
        Repository.init(context)
    }

    @Test
    fun refreshCannotRestoreAnEarlierSessionForTheSameLogin() = runBlocking<Unit> {
        val original = Contributions("octocat", 0, emptyList())
        val replacement = UserData(original.copy(totalLastYear = 2), null, 2L)
        val staleAvatar = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val currentAvatar = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        val avatarStarted = CompletableDeferred<Unit>()
        val releaseAvatar = CountDownLatch(1)

        Repository.signIn(Lookup(UserData(original, null, 1L), null))
        try {
            val refresh = async {
                Repository.refresh(
                    { original },
                    { Profile(it, null, "https://example.com/avatar") },
                    {
                        avatarStarted.complete(Unit)
                        check(releaseAvatar.await(15, TimeUnit.SECONDS))
                        staleAvatar
                    },
                )
            }
            try {
                withTimeout(15_000) { avatarStarted.await() }
                Repository.signOut()
                Repository.signIn(Lookup(replacement, currentAvatar))
            } finally {
                releaseAvatar.countDown()
            }

            assertFalse(refresh.await())
            assertSame(replacement, Repository.data.value)
            assertSame(currentAvatar, Repository.avatar.value)
            assertSame(RefreshState.Idle, Repository.refreshState.value)
        } finally {
            Repository.signOut()
        }
    }

    @Test
    fun cancelledRefreshClearsLoadingState() {
        val calendar = Contributions("octocat", 0, emptyList())
        Repository.signIn(Lookup(UserData(calendar, null, 1L), null))
        try {
            assertThrows(CancellationException::class.java) {
                runBlocking {
                    Repository.refresh({ throw CancellationException() }, { error("Unexpected profile fetch") }, { null })
                }
            }
            assertSame(RefreshState.Idle, Repository.refreshState.value)
        } finally {
            Repository.signOut()
        }
    }
}
