package com.example.githubwidget.data

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.githubwidget.R
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.TimeUnit

class AppUpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if (AppUpdateNotifications.check(applicationContext)) Result.success() else Result.retry()
}

object AppUpdateNotifications {
    internal const val CHANNEL_ID = "app_updates"
    private const val NOTIFICATION_ID = 1
    private const val ENABLED = "enabled"
    private const val PERIODIC = "app_update_periodic"
    private const val ON_OPEN = "app_update_on_open"
    private const val CHECK_INTERVAL_MS = 60 * 60 * 1000L
    private val checkLock = Mutex()
    private val notificationLock = Any()
    private val network = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    private fun prefs(context: Context) =
        context.getSharedPreferences("app_update_notifications", Context.MODE_PRIVATE)

    fun isEnabled(context: Context) = prefs(context).getBoolean(ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        synchronized(notificationLock) {
            prefs(context).edit().putBoolean(ENABLED, enabled).apply()
            if (!enabled) {
                context.getSystemService(NotificationManager::class.java)?.cancel(CHANNEL_ID, NOTIFICATION_ID)
            }
            if (enabled) {
                checkOnOpen(context)
            } else {
                WorkManager.getInstance(context).apply {
                    cancelUniqueWork(PERIODIC)
                    cancelUniqueWork(ON_OPEN)
                }
            }
        }
    }

    fun checkOnOpen(context: Context) {
        if (!isEnabled(context) || !canNotify(context)) return
        val work = WorkManager.getInstance(context)
        work.enqueueUniquePeriodicWork(
            PERIODIC, ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<AppUpdateWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(1, TimeUnit.DAYS)
                .setConstraints(network)
                .build(),
        )
        work.enqueueUniqueWork(
            ON_OPEN, ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<AppUpdateWorker>().setConstraints(network).build(),
        )
    }

    internal fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    internal suspend fun check(
        context: Context,
        installed: String? = AppUpdate.currentVersion(context),
        now: Long = System.currentTimeMillis(),
        fetch: suspend (Context) -> kotlin.Result<AppUpdateInfo?> = AppUpdate::check,
    ): Boolean = checkLock.withLock {
        val identity = installed?.let(AppUpdate::versionIdentity) ?: return@withLock true
        if (!isEnabled(context) || !canNotify(context)) return@withLock true
        val prefs = prefs(context)
        val lastCheck = prefs.getLong("checked_at", 0)
        if (prefs.getString("checked_installed", null) == identity &&
            now - lastCheck in 0 until CHECK_INTERVAL_MS
        ) return@withLock true
        val result = fetch(context)
        if (result.isFailure) return@withLock false
        synchronized(notificationLock) {
            if (!isEnabled(context) || !canNotify(context)) return@synchronized
            val info = result.getOrNull()
            if (info == null) {
                context.getSystemService(NotificationManager::class.java)?.cancel(CHANNEL_ID, NOTIFICATION_ID)
            } else {
                val key = "notified_$identity"
                val previous = prefs.getString(key, null)
                if (previous == null || AppUpdate.isNewer(info.latestVersion, previous)) {
                    if (!post(context, info)) return@withLock false
                    prefs.edit().putString(key, info.latestVersion).apply()
                }
            }
            prefs.edit().putLong("checked_at", now).putString("checked_installed", identity).apply()
        }
        true
    }

    private fun post(context: Context, info: AppUpdateInfo): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "App updates", NotificationManager.IMPORTANCE_DEFAULT),
        )
        if (!canNotify(context)) return false
        val openRelease = PendingIntent.getActivity(
            context, 0, Intent(Intent.ACTION_VIEW, Uri.parse(info.pageUrl)), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("GH Widgets ${info.latestVersion} is available")
            .setContentText("View the official release on GitHub.")
            .setContentIntent(openRelease)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        return try {
            manager.notify(CHANNEL_ID, NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}
