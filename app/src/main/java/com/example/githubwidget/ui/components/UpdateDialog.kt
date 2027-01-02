package com.example.githubwidget.ui.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.githubwidget.R
import com.example.githubwidget.data.AppUpdate
import com.example.githubwidget.data.AppUpdateInfo
import com.example.githubwidget.ui.theme.AppTheme
import kotlinx.coroutines.launch

/**
 * In-app update dialog: downloads the release APK directly with a progress bar
 * and opens Android's package installer sheet so the user doesn't have to leave
 * the app or hunt through Downloads.
 */
@Composable
fun AppUpdateDialog(
    info: AppUpdateInfo,
    currentVersion: String?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var downloading by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    val canDirectDownload = info.downloadUrl.endsWith(".apk", ignoreCase = true)

    AlertDialog(
        onDismissRequest = {
            if (!downloading) onDismiss()
        },
        containerColor = AppTheme.colors.card,
        shape = MaterialTheme.shapes.extraLarge,
        title = {
            Text(
                stringResource(if (downloading) R.string.update_downloading_title else R.string.update_available_title),
                style = MaterialTheme.typography.headlineSmall,
                color = AppTheme.colors.textPrimary,
            )
        },
        text = {
            Column(Modifier.fillMaxWidth()) {
                val versionLine = if (currentVersion != null) {
                    stringResource(R.string.update_version_out_current, info.latestVersion, currentVersion)
                } else {
                    stringResource(R.string.update_version_out, info.latestVersion)
                }
                Text(
                    when {
                        downloading -> {
                            val pct = progress?.let { " ${(it * 100).toInt()}%" } ?: ""
                            stringResource(R.string.update_downloading_body, info.latestVersion, pct)
                        }
                        error != null -> error!!
                        else -> stringResource(R.string.update_tap_body, versionLine)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (error != null) MaterialTheme.colorScheme.error else AppTheme.colors.textSecondary,
                )
                if (downloading) {
                    Spacer(Modifier.height(16.dp))
                    val p = progress
                    if (p != null) {
                        LinearProgressIndicator(
                            progress = { p },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {
            if (!downloading) {
                TextButton(onClick = {
                    AppUpdate.markPrompted(context, info.latestVersion)
                    if (!canDirectDownload) {
                        onDismiss()
                        try {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadUrl))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        } catch (_: ActivityNotFoundException) {}
                        return@TextButton
                    }
                    downloading = true
                    progress = null
                    error = null
                    scope.launch {
                        AppUpdate.downloadAndInstall(context, info) { p -> progress = p }
                            .onSuccess {
                                downloading = false
                                onDismiss()
                            }
                            .onFailure {
                                downloading = false
                                error = context.getString(R.string.update_download_failed)
                            }
                    }
                }) {
                    Text(stringResource(if (error != null) R.string.action_retry else R.string.update_action))
                }
            }
        },
        dismissButton = {
            if (!downloading) {
                if (error != null) {
                    TextButton(onClick = {
                        onDismiss()
                        try {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(info.downloadUrl))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        } catch (_: ActivityNotFoundException) {}
                    }) {
                        Text(stringResource(R.string.update_open_browser))
                    }
                } else {
                    TextButton(onClick = {
                        AppUpdate.markPrompted(context, info.latestVersion)
                        onDismiss()
                    }) {
                        Text(stringResource(R.string.action_later))
                    }
                }
            }
        },
    )
}
