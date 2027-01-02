package com.example.githubwidget.ui.settings

import android.Manifest
import android.app.Activity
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
import androidx.annotation.StringRes
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.githubwidget.R
import com.example.githubwidget.data.AppLanguage
import com.example.githubwidget.data.AppUpdate
import com.example.githubwidget.data.AppUpdateInfo
import com.example.githubwidget.data.RefreshState
import com.example.githubwidget.data.Repository
import com.example.githubwidget.ui.components.phoneContentGutter
import com.example.githubwidget.ui.components.AddWidgetHelpSheet
import com.example.githubwidget.ui.components.AppIcons
import com.example.githubwidget.ui.components.AppUpdateDialog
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val selectedLanguage by Repository.language.collectAsState()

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
            Toast.makeText(context, context.getString(R.string.settings_notifications_permission), Toast.LENGTH_SHORT).show()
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
                title = stringResource(R.string.settings_title),
                subtitle = stringResource(R.string.settings_subtitle),
            )
        }

        // -------------------------------------------------- language
        item {
            SettingsGroup(stringResource(R.string.settings_language_title)) {
                Text(
                    stringResource(R.string.settings_language_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary,
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AppLanguage.entries.forEach { lang ->
                        val label = if (lang == AppLanguage.SYSTEM) {
                            stringResource(R.string.language_system)
                        } else {
                            lang.nativeName
                        }
                        FilterChip(
                            selected = selectedLanguage == lang.tag,
                            onClick = {
                                if (selectedLanguage != lang.tag) {
                                    Repository.setLanguage(lang.tag)
                                    (context as? Activity)?.recreate()
                                }
                            },
                            label = { Text(label) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
        }

        // -------------------------------------------------- widget
        item {
            SettingsGroup(stringResource(R.string.settings_group_widget)) {
                NavRow(
                    title = stringResource(R.string.settings_add_home),
                    icon = Icons.Rounded.Add,
                    flatIcon = true,
                    onClick = { if (!WidgetPinning.request(context)) showHelp = true },
                )
                Hairline()
                NavRow(
                    title = stringResource(R.string.settings_live_wallpaper),
                    subtitle = stringResource(R.string.settings_live_wallpaper_sub),
                    icon = AppIcons.Graph,
                    flatIcon = true,
                    onClick = { openLiveWallpaperPicker(context) },
                )
                Hairline()
                NavRow(
                    title = stringResource(R.string.settings_how_to_add),
                    icon = Icons.Rounded.Info,
                    flatIcon = true,
                    onClick = { showHelp = true },
                )
                Hairline()
                NavRow(
                    title = stringResource(R.string.settings_reset_appearance),
                    subtitle = stringResource(R.string.settings_reset_appearance_sub),
                    icon = Icons.Rounded.Edit,
                    flatIcon = true,
                    onClick = { confirmReset = true },
                )
            }
        }

        // -------------------------------------------------- updates
        item {
            SettingsGroup(stringResource(R.string.settings_group_refresh)) {
                Text(
                    stringResource(R.string.settings_refresh_interval),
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
                            label = {
                                Text(
                                    if (hours == 1) stringResource(R.string.settings_hour_one)
                                    else stringResource(R.string.settings_hour_many, hours),
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    stringResource(R.string.settings_refresh_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                Hairline()
                val loading = refreshState is RefreshState.Loading
                val failed = refreshState as? RefreshState.Failed
                NavRow(
                    title = stringResource(R.string.settings_refresh_now),
                    icon = Icons.Rounded.Refresh,
                    flatIcon = true,
                    subtitle = when {
                        loading -> stringResource(R.string.settings_updating)
                        failed != null -> failed.message
                        else -> lastUpdated(context, data?.fetchedAt, now)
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
                            stringResource(R.string.settings_streak_reminder),
                            style = MaterialTheme.typography.titleSmall,
                            color = AppTheme.colors.textPrimary,
                        )
                        Text(
                            stringResource(R.string.settings_streak_reminder_sub),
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
            SettingsGroup(stringResource(R.string.settings_group_profile)) {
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
                        stringResource(R.string.settings_switch_account),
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
                                                    context.getString(R.string.settings_switch_failed, account),
                                                    Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        }
                                    }
                                },
                                label = {
                                    Text(if (isSwitching) stringResource(R.string.settings_switching) else "@$account")
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                SecondaryButton(stringResource(R.string.settings_add_or_change_account), onChangeAccount, Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                Hairline()
                NavRow(
                    title = stringResource(R.string.settings_open_profile_github),
                    icon = Icons.Rounded.AccountCircle,
                    flatIcon = true,
                    onClick = { openUrl(context, "https://github.com/$login") },
                )
                Hairline()
                NavRow(
                    title = stringResource(R.string.settings_remove_profile),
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
            SettingsGroup(stringResource(R.string.settings_group_help)) {
                FAQS.forEachIndexed { i, (qRes, aRes) ->
                    if (i > 0) Hairline()
                    FaqItem(stringResource(qRes), stringResource(aRes))
                }
            }
        }

        // -------------------------------------------------- about
        item {
            SettingsGroup(stringResource(R.string.settings_group_about)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 8.dp),
                ) {
                    Icon(AppIcons.Graph, null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            color = AppTheme.colors.textPrimary,
                        )
                        if (version != null) {
                            Text(
                                stringResource(R.string.settings_version, version),
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppTheme.colors.textSecondary,
                            )
                        }
                    }
                }
                Text(
                    stringResource(R.string.settings_privacy_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppTheme.colors.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                Hairline()
                UpdateCheckRow(version)
                Hairline()
                NavRow(
                    title = stringResource(R.string.settings_project_github),
                    subtitle = stringResource(R.string.settings_project_github_sub),
                    icon = Icons.Rounded.Favorite,
                    flatIcon = true,
                    onClick = { openUrl(context, PROJECT_URL) },
                )
                Hairline()
                NavRow(
                    title = "@mrduhlol",
                    subtitle = stringResource(R.string.settings_developer_github_sub),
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
            title = stringResource(R.string.settings_reset_dialog_title),
            body = stringResource(R.string.settings_reset_dialog_body),
            confirm = stringResource(R.string.action_reset),
            onConfirm = {
                confirmReset = false
                Repository.resetDesign()
            },
            onDismiss = { confirmReset = false },
        )
    }

    if (confirmSignOut) {
        ConfirmDialog(
            title = stringResource(R.string.settings_remove_dialog_title),
            body = stringResource(R.string.settings_remove_dialog_body),
            confirm = stringResource(R.string.settings_remove_dialog_confirm),
            danger = true,
            onConfirm = {
                confirmSignOut = false
                scope.launch {
                    if (!withContext(Dispatchers.IO) { Repository.signOut() }) {
                        Toast.makeText(context, context.getString(R.string.settings_remove_failed), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { confirmSignOut = false },
        )
    }
}

// ------------------------------------------------------------------ app update

/** "Check for updates" row: compares the installed version with the latest GitHub Release. */
@Composable
private fun UpdateCheckRow(currentVersion: String?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    var available by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var status by rememberSaveable { mutableStateOf<String?>(null) }
    var showDialog by rememberSaveable { mutableStateOf(false) }

    NavRow(
        title = stringResource(R.string.settings_check_updates),
        subtitle = when {
            checking -> stringResource(R.string.settings_checking)
            available != null -> stringResource(R.string.settings_version_available, available!!.latestVersion)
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
                            status = context.getString(R.string.settings_up_to_date)
                        }
                    }
                    .onFailure {
                        checking = false
                        status = context.getString(R.string.settings_check_failed)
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

private val FAQS: List<Pair<Int, Int>> = listOf(
    R.string.faq_private_q to R.string.faq_private_a,
    R.string.faq_frequency_q to R.string.faq_frequency_a,
    R.string.faq_empty_q to R.string.faq_empty_a,
    R.string.faq_resize_q to R.string.faq_resize_a,
)

@Composable
private fun FaqItem(question: String, answer: String) {
    var open by rememberSaveable(question) { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (open) 90f else 0f,
        animationSpec = ExpressiveMotion.defaultSpatial(),
        label = "faqChevron",
    )
    val stateDesc = stringResource(if (open) R.string.settings_faq_expanded else R.string.settings_faq_collapsed)
    val clickLabel = stringResource(if (open) R.string.settings_faq_hide else R.string.settings_faq_show)
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(MaterialTheme.shapes.medium)
                .semantics { stateDescription = stateDesc }
                .clickable(role = Role.Button, onClickLabel = clickLabel) { open = !open }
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
                Text(stringResource(R.string.action_cancel), style = MaterialTheme.typography.labelLarge, color = AppTheme.colors.textSecondary)
            }
        },
    )
}

// ------------------------------------------------------------------ helpers

private fun lastUpdated(context: Context, fetchedAt: Long?, now: Long): String {
    if (fetchedAt == null || fetchedAt <= 0L) return context.getString(R.string.settings_not_updated_yet)
    val age = now - fetchedAt
    if (age < DateUtils.MINUTE_IN_MILLIS) return context.getString(R.string.settings_updated_just_now)
    val rel = DateUtils.getRelativeTimeSpanString(fetchedAt, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
    return context.getString(R.string.settings_updated_relative, rel)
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
            Toast.makeText(context, context.getString(R.string.settings_live_wallpaper_unsupported), Toast.LENGTH_SHORT).show()
        }
    }
}
