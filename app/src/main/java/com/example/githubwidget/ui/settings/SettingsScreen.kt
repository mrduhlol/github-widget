package com.example.githubwidget.ui.settings

import android.Manifest
import android.app.WallpaperManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.githubwidget.data.AppUpdate
import com.example.githubwidget.data.AppUpdateInfo
import com.example.githubwidget.data.AppUpdateNotifications
import com.example.githubwidget.data.RefreshState
import com.example.githubwidget.data.Repository
import com.example.githubwidget.ui.components.phoneContentGutter
import com.example.githubwidget.ui.components.AddWidgetHelpSheet
import com.example.githubwidget.ui.components.AppIcons
import com.example.githubwidget.ui.components.AppUpdateDialog
import com.example.githubwidget.ui.components.ToggleRow
import com.example.githubwidget.ui.components.Avatar
import com.example.githubwidget.ui.components.ExpressiveLoadingIndicator
import com.example.githubwidget.ui.components.Hairline
import com.example.githubwidget.ui.components.NavRow
import com.example.githubwidget.ui.components.ScreenHeader
import com.example.githubwidget.ui.components.SecondaryButton
import com.example.githubwidget.ui.components.WidgetPinning
import com.example.githubwidget.ui.theme.AppTheme
import com.example.githubwidget.ui.theme.ExpressiveMotion
import com.example.githubwidget.wallpaper.HeatmapWallpaperService
import com.example.githubwidget.widget.StreakReminderWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PROJECT_URL = "https://github.com/mrduhlol/github-widget"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(onChangeAccount: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val username by Repository.username.collectAsState()
    val savedAccounts by Repository.savedAccounts.collectAsState()
    val data by Repository.data.collectAsState()
    val avatar by Repository.avatar.collectAsState()
    val refreshHours by Repository.refreshHours.collectAsState()
    val refreshState by Repository.refreshState.collectAsState()

    var showHelp by rememberSaveable { mutableStateOf(false) }
    var confirmReset by rememberSaveable { mutableStateOf(false) }
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    var switchingAccount by remember { mutableStateOf<String?>(null) }
    var streakReminderEnabled by remember { mutableStateOf(StreakReminderWorker.isEnabled(context)) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            StreakReminderWorker.setEnabled(context, true)
            streakReminderEnabled = true
        } else {
            StreakReminderWorker.setEnabled(context, false)
            streakReminderEnabled = false
            Toast.makeText(context, "Allow notifications to enable Streak Rescue.", Toast.LENGTH_SHORT).show()
        }
    }

    val login = data?.profile?.login ?: username
    val displayName = data?.profile?.displayName ?: login
    val version = remember { appVersion(context) }

    // Tick once a minute so "Updated 3 min ago" stays truthful.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            now = System.currentTimeMillis()
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = phoneContentGutter(20.dp), end = phoneContentGutter(20.dp), top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        item {
            ScreenHeader(
                title = "Settings",
                subtitle = "Manage your home-screen widgets and the GitHub activity they show.",
            )
        }

        // -------------------------------------------------- widget
        item {
            SettingsGroup("Widget management") {
                NavRow(
                    title = "Add to home screen",
                    icon = Icons.Rounded.Add,
                    flatIcon = true,
                    onClick = { if (!WidgetPinning.request(context)) showHelp = true },
                )
                Hairline()
                NavRow(
                    title = "Set as live wallpaper",
                    subtitle = "OLED twinkling contribution heatmap",
                    icon = AppIcons.Graph,
                    flatIcon = true,
                    onClick = { openLiveWallpaperPicker(context) },
                )
                Hairline()
                NavRow(
                    title = "How to add the widget",
                    icon = Icons.Rounded.Info,
                    flatIcon = true,
                    onClick = { showHelp = true },
                )
                Hairline()
                NavRow(
                    title = "Reset appearance",
                    subtitle = "Restore default colors and layout",
                    icon = Icons.Rounded.Edit,
                    flatIcon = true,
                    onClick = { confirmReset = true },
                )
            }
        }

        // -------------------------------------------------- updates
        item {
            SettingsGroup("Widget refresh") {
                Text(
                    "Automatic refresh interval",
                    style = MaterialTheme.typography.titleSmall,
                    color = AppTheme.colors.textPrimary,
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Repository.REFRESH_CHOICES.forEach { hours ->
                        FilterChip(
                            selected = refreshHours == hours,
                            onClick = { Repository.setRefreshHours(hours) },
                            label = { Text(if (hours == 1) "1 hour" else "$hours hours") },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Widgets update automatically. Use Refresh now to check for new activity.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                Hairline()
                val loading = refreshState is RefreshState.Loading
                val failed = refreshState as? RefreshState.Failed
                NavRow(
                    title = "Refresh now",
                    icon = Icons.Rounded.Refresh,
                    flatIcon = true,
                    subtitle = when {
                        loading -> "Updating…"
                        failed != null -> failed.message
                        else -> lastUpdated(data?.fetchedAt, now)
                    },
                    onClick = { if (!loading) Repository.refreshAsync(includeReviewWidgets = true) },
                    trailing = if (loading) {
                        {
                            ExpressiveLoadingIndicator(
                                Modifier.padding(end = 4.dp).size(20.dp),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        null
                    },
                )
                Hairline()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Streak Rescue reminder",
                            style = MaterialTheme.typography.titleSmall,
                            color = AppTheme.colors.textPrimary,
                        )
                        Text(
                            "9 PM nudge only if your streak is active and you have 0 commits today",
                            style = MaterialTheme.typography.bodySmall,
                            color = AppTheme.colors.textSecondary,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Switch(
                        checked = streakReminderEnabled,
                        onCheckedChange = { wantEnabled ->
                            if (!wantEnabled) {
                                StreakReminderWorker.setEnabled(context, false)
                                streakReminderEnabled = false
                            } else if (Build.VERSION.SDK_INT >= 33 &&
                                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                StreakReminderWorker.setEnabled(context, true)
                                streakReminderEnabled = true
                            }
                        },
                    )
                }
            }
        }

        // -------------------------------------------------- account
        item {
            SettingsGroup("GitHub profile") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    Avatar(avatar, displayName, 52.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = AppTheme.colors.textPrimary,
                        )
                        Text(
                            "@$login",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AppTheme.colors.textSecondary,
                        )
                    }
                }
                if (savedAccounts.size > 1) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Switch account",
                        style = MaterialTheme.typography.titleSmall,
                        color = AppTheme.colors.textPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        savedAccounts.forEach { account ->
                            val isCurrent = account.equals(login, ignoreCase = true)
                            val isSwitching = switchingAccount.equals(account, ignoreCase = true)
                            FilterChip(
                                selected = isCurrent,
                                enabled = switchingAccount == null,
                                onClick = {
                                    if (!isCurrent) {
                                        switchingAccount = account
                                        scope.launch {
                                            val result = Repository.switchAccount(account)
                                            switchingAccount = null
                                            result.onFailure {
                                                Toast.makeText(
                                                    context,
                                                    "Could not switch to @$account",
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        }
                                    }
                                },
                                label = {
                                    Text(if (isSwitching) "Switching…" else "@$account")
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                SecondaryButton("Add or change GitHub account", onChangeAccount, Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Hairline()
                NavRow(
                    title = "Open profile on GitHub",
                    icon = Icons.Rounded.AccountCircle,
                    flatIcon = true,
                    onClick = { openUrl(context, "https://github.com/$login") },
                )
                Hairline()
                NavRow(
                    title = "Remove GitHub profile",
                    icon = Icons.AutoMirrored.Rounded.ExitToApp,
                    iconTint = AppTheme.colors.danger,
                    titleColor = AppTheme.colors.danger,
                    flatIcon = true,
                    onClick = { confirmSignOut = true },
                    trailing = {},
                )
            }
        }

        // -------------------------------------------------- help
        item {
            SettingsGroup("Help") {
                FAQS.forEachIndexed { i, (q, a) ->
                    if (i > 0) Hairline()
                    FaqItem(q, a)
                }
            }
        }

        // -------------------------------------------------- about
        item {
            SettingsGroup("App info") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    Icon(AppIcons.Graph, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "GH Widgets",
                            style = MaterialTheme.typography.titleMedium,
                            color = AppTheme.colors.textPrimary,
                        )
                        if (version != null) {
                            Text(
                                "Version $version",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppTheme.colors.textSecondary,
                            )
                        }
                    }
                }
                Text(
                    "Data comes from GitHub's public contribution graph. No sign-in, no password, " +
                        "nothing leaves your phone except your username.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                Hairline()
                UpdateCheckRow(version)
                Hairline()
                AppUpdateNotificationsRow()
                Hairline()
                NavRow(
                    title = "Project on GitHub",
                    subtitle = "Source code and feedback",
                    icon = Icons.Rounded.Favorite,
                    flatIcon = true,
                    onClick = { openUrl(context, PROJECT_URL) },
                )
                Hairline()
                NavRow(
                    title = "@mrduhlol",
                    subtitle = "Developer on GitHub",
                    icon = Icons.Rounded.AccountCircle,
                    flatIcon = true,
                    onClick = { openUrl(context, "https://github.com/mrduhlol") },
                )
            }
        }
    }

    if (showHelp) {
        AddWidgetHelpSheet(onDismiss = { showHelp = false })
    }

    if (confirmReset) {
        ConfirmDialog(
            title = "Reset widget appearance?",
            body = "This restores the default colors, layout and other style choices for your widget.",
            confirm = "Reset",
            onConfirm = {
                confirmReset = false
                Repository.resetDesign()
            },
            onDismiss = { confirmReset = false },
        )
    }

    if (confirmSignOut) {
        ConfirmDialog(
            title = "Remove GitHub profile?",
            body = "Your widget will be empty until you enter a GitHub username again. Your widget appearance is kept.",
            confirm = "Remove profile",
            danger = true,
            onConfirm = {
                confirmSignOut = false
                Repository.signOut()
            },
            onDismiss = { confirmSignOut = false },
        )
    }
}

// ------------------------------------------------------------------ app update

/** "Check for updates" row: compares the installed version with the latest GitHub Release. */
@Composable
private fun AppUpdateNotificationsRow() {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(AppUpdateNotifications.isEnabled(context)) }
    fun setEnabled(value: Boolean) {
        enabled = value
        AppUpdateNotifications.setEnabled(context, value)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted && AppUpdateNotifications.canNotify(context)) {
            setEnabled(true)
        } else {
            Toast.makeText(context, "Allow App updates notifications in Android settings.", Toast.LENGTH_SHORT).show()
        }
    }
    ToggleRow(
        title = "App update notifications",
        checked = enabled,
        subtitle = "Get a notification when a stable update is available.",
        onCheckedChange = { value ->
            when {
                !value -> setEnabled(false)
                Build.VERSION.SDK_INT >= 33 &&
                    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                AppUpdateNotifications.canNotify(context) -> setEnabled(true)
                else -> Toast.makeText(context, "Allow App updates notifications in Android settings.", Toast.LENGTH_SHORT).show()
            }
        },
    )
}

@Composable
private fun UpdateCheckRow(currentVersion: String?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var available by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var status by rememberSaveable { mutableStateOf<String?>(null) }
    var showDialog by rememberSaveable { mutableStateOf(false) }

    NavRow(
        title = "Check for updates",
        subtitle = when {
            checking -> "Checking…"
            available != null -> "Version ${available!!.latestVersion} available"
            status != null -> status
            else -> null
        },
        icon = AppIcons.Download,
        flatIcon = true,
        onClick = {
            if (checking) return@NavRow
            checking = true
            status = null
            available = null
            showDialog = false
            scope.launch {
                AppUpdate.check(context)
                    .onSuccess { info ->
                        checking = false
                        if (info != null) {
                            available = info
                            showDialog = true
                        } else {
                            available = null
                            status = "You're up to date"
                        }
                    }
                    .onFailure {
                        checking = false
                        status = "Couldn't check — try again later"
                    }
            }
        },
        trailing = if (checking) {
            {
                ExpressiveLoadingIndicator(
                    Modifier.padding(end = 4.dp).size(20.dp),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            null
        },
    )

    val info = available
    if (showDialog && info != null) {
        AppUpdateDialog(
            info = info,
            currentVersion = currentVersion,
            onDismiss = {
                showDialog = false
                AppUpdate.markPrompted(context, info.latestVersion)
            },
        )
    }
}

// ------------------------------------------------------------------ groups

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            title,
            modifier = Modifier.padding(bottom = 12.dp).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = AppTheme.colors.textPrimary,
        )
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp), content = content)
        }
    }
}

// ------------------------------------------------------------------ help

private val FAQS = listOf(
    "Why don't I see private contributions?" to
        "GitHub only shares them if you allow it. On GitHub, open your profile settings and turn on " +
        "“Include private contributions on my profile”. They'll show up here after the next update.",
    "How often does it update?" to
        "On its own every few hours (you can pick how often above). Opening this app always gets the latest right away.",
    "The widget looks empty or old" to
        "Open this app once to refresh it, and check that your phone is connected to the internet.",
    "Can I make it bigger?" to
        "Yes. Touch and hold the widget on your home screen, then drag its edges. A wider widget shows more weeks.",
)

@Composable
private fun FaqItem(question: String, answer: String) {
    var open by rememberSaveable(question) { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (open) 90f else 0f,
        animationSpec = ExpressiveMotion.defaultSpatial(),
        label = "faqChevron",
    )
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(MaterialTheme.shapes.medium)
                .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
                .clickable(role = Role.Button, onClickLabel = if (open) "Hide answer" else "Show answer") { open = !open }
                .padding(horizontal = 4.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                question,
                style = MaterialTheme.typography.bodyLarge,
                color = AppTheme.colors.textPrimary,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight, null,
                Modifier.rotate(rotation),
                tint = AppTheme.colors.textTertiary,
            )
        }
        AnimatedVisibility(
            open,
            enter = fadeIn(ExpressiveMotion.defaultEffects()) + expandVertically(ExpressiveMotion.defaultSpatial()),
            exit = fadeOut(ExpressiveMotion.defaultEffects()) + shrinkVertically(ExpressiveMotion.defaultSpatial()),
        ) {
            Text(
                answer,
                style = MaterialTheme.typography.bodyMedium,
                color = AppTheme.colors.textSecondary,
                modifier = Modifier.padding(start = 4.dp, end = 32.dp, bottom = 14.dp),
            )
        }
    }
}

// ------------------------------------------------------------------ dialogs

@Composable
private fun ConfirmDialog(
    title: String,
    body: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AppTheme.colors.card,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall, color = AppTheme.colors.textPrimary) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium, color = AppTheme.colors.textSecondary) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = CircleShape,
                modifier = Modifier.heightIn(min = 48.dp),
                colors = if (danger) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
            ) {
                Text(confirm, style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel", style = MaterialTheme.typography.labelLarge, color = AppTheme.colors.textSecondary)
            }
        },
    )
}

// ------------------------------------------------------------------ helpers

private fun lastUpdated(fetchedAt: Long?, now: Long): String {
    if (fetchedAt == null || fetchedAt <= 0L) return "Not updated yet"
    val age = now - fetchedAt
    if (age < DateUtils.MINUTE_IN_MILLIS) return "Updated just now"
    val rel = DateUtils.getRelativeTimeSpanString(fetchedAt, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
    return "Updated $rel"
}

private fun appVersion(context: Context): String? = runCatching {
    context.packageManager.getPackageInfo(context.packageName, 0).versionName
}.getOrNull()

private fun openUrl(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // No browser installed; nothing sensible to do.
    }
}

private fun openLiveWallpaperPicker(context: Context) {
    val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
        putExtra(
            WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
            ComponentName(context, HeatmapWallpaperService::class.java),
        )
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(direct)
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(
                Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "Live wallpapers are not supported on this device.", Toast.LENGTH_SHORT).show()
        }
    }
}
