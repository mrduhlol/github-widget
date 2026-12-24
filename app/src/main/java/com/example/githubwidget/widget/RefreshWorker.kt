package com.example.githubwidget.widget

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.githubwidget.data.Repository
import java.util.concurrent.TimeUnit

/** Background refresh: downloads fresh data and repaints the widgets. */
class RefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        Repository.init(applicationContext)
        if (!Repository.hasUser) return Result.success()
        val outcome = Repository.refreshWidgets()
        return if (outcome == Repository.RefreshOutcome.TRANSIENT_FAILURE && runAttemptCount + 1 < MAX_ATTEMPTS) {
            Result.retry()
        } else {
            Result.success()
        }
    }

    companion object {
        private const val PERIODIC = "refresh_periodic"
        private const val ONCE = "refresh_once"
        private const val MAX_ATTEMPTS = 3

        private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(context: Context, hours: Int, replace: Boolean = false) = Repository.scheduleForSignedInAccount {
            val request = PeriodicWorkRequestBuilder<RefreshWorker>(hours.toLong(), TimeUnit.HOURS)
                .setConstraints(online)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC,
                if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        /** Refresh as soon as the network allows (e.g. a widget was just added). */
        fun runOnce(context: Context, followUp: Boolean = false) = Repository.scheduleForSignedInAccount {
            WorkManager.getInstance(context).enqueueUniqueWork(
                ONCE,
                if (followUp) ExistingWorkPolicy.APPEND_OR_REPLACE else ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<RefreshWorker>().setConstraints(online).build(),
            )
        }

        fun cancel(context: Context) {
            val wm = WorkManager.getInstance(context)
            wm.cancelUniqueWork(PERIODIC)
            wm.cancelUniqueWork(ONCE)
        }
    }
}
