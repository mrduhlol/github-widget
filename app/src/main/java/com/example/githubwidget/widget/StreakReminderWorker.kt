package com.example.githubwidget.widget

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.githubwidget.MainActivity
import com.example.githubwidget.R
import com.example.githubwidget.data.AppLocale
import com.example.githubwidget.data.Repository
import com.example.githubwidget.data.Stats
import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

class StreakReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val context = AppLocale.wrap(applicationContext)
        Repository.init(context)
        if (!isEnabled(context)) return Result.success()
        val data = Repository.data.value ?: return Result.success()
        val stats = Stats.from(data.contributions)
        if (stats.currentStreak <= 0 || stats.today != 0) return Result.success()
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val manager = context.getSystemService(NotificationManager::class.java) ?: return Result.success()
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.notification_streak_channel), NotificationManager.IMPORTANCE_DEFAULT)
        )
        val openApp = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.notification_streak_title, stats.currentStreak))
            .setContentText(context.getString(R.string.notification_streak_body))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()
        manager.notify(CHANNEL_ID, 1, notification)
        return Result.success()
    }

    companion object {
        private const val CHANNEL_ID = "streak_rescue"
        private const val WORK_NAME = "streak_reminder"
        private const val ENABLED_KEY = "streak_reminder_enabled"

        private fun preferences(context: Context) =
            context.getSharedPreferences("github_widget_prefs", Context.MODE_PRIVATE)

        fun isEnabled(context: Context): Boolean = preferences(context).getBoolean(ENABLED_KEY, false)

        fun setEnabled(context: Context, enabled: Boolean) {
            preferences(context).edit().putBoolean(ENABLED_KEY, enabled).apply()
            if (enabled) schedule(context) else cancel(context)
        }

        fun schedule(context: Context) {
            val now = ZonedDateTime.now()
            val tonight = now.with(LocalTime.of(21, 0))
            val next = if (tonight.isBefore(now)) tonight.plusDays(1) else tonight
            val request = PeriodicWorkRequestBuilder<StreakReminderWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(Duration.between(now, next).toMillis(), TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
